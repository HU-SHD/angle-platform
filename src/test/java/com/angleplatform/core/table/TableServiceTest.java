package com.angleplatform.core.table;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TableServiceTest {

    @TempDir
    Path temp;

    private final TableService service = new TableService();

    @Test
    void convertsCsvToXlsxAndBackWithQuotedValues() throws Exception {
        Path csv = temp.resolve("people.csv");
        Files.writeString(csv,
                "name,role,note\n"
                        + "\"张三, A\",开发,\"第一行\n第二行\"\n"
                        + "李四,测试,\"say \"\"hi\"\"\"\n");

        TableConversionResult toExcel = service.convert(csv, temp.resolve("excel"), TableFormat.XLSX, false);
        Path xlsx = toExcel.primaryTarget();
        assertTrue(Files.isRegularFile(xlsx));

        TableWorkbook workbook = service.read(xlsx);
        assertEquals(1, workbook.sheets().size());
        List<List<String>> rows = workbook.sheets().get(0).rows();
        assertEquals(3, rows.size());
        assertEquals("张三, A", rows.get(1).get(0));
        assertEquals("第一行\n第二行", rows.get(1).get(2));
        assertEquals("say \"hi\"", rows.get(2).get(2));

        TableConversionResult toCsv = service.convert(xlsx, temp.resolve("csv-back"), TableFormat.CSV, false);
        String back = Files.readString(toCsv.primaryTarget());
        assertTrue(back.startsWith("\uFEFF"));
        assertTrue(back.contains("\"张三, A\""));
        assertTrue(back.contains("\"say \"\"hi\"\"\""));
    }

    @Test
    void convertsTsvToExcelAndTxt() throws Exception {
        Path txt = temp.resolve("data.txt");
        Files.writeString(txt, "name\tage\nAlice\t20\nBob\t30\n");

        TableConversionResult toExcel = service.convert(txt, temp.resolve("excel"), TableFormat.XLSX, false);
        TableWorkbook workbook = service.read(toExcel.primaryTarget());
        assertEquals(List.of("name", "age"), workbook.sheets().get(0).rows().get(0));
        assertEquals("30", workbook.sheets().get(0).rows().get(2).get(1));

        TableConversionResult toTxt = service.convert(toExcel.primaryTarget(), temp.resolve("txt-back"),
                TableFormat.TXT, false);
        String back = Files.readString(toTxt.primaryTarget());
        assertTrue(back.contains("name\tage"));
        assertTrue(back.contains("Bob\t30"));
    }

    @Test
    void writesMultipleSheetsAndSplitsThemWhenTargetIsCsv() throws Exception {
        TableWorkbook source = new TableWorkbook(List.of(
                new TableSheet("用户", List.of(List.of("id", "name"), List.of("1", "张三"))),
                new TableSheet("订单", List.of(List.of("id", "amount"), List.of("1", "99.5")))
        ));
        Path xlsx = temp.resolve("multi.xlsx");
        service.writeWorkbook(source, xlsx, true);

        TableConversionResult result = service.convert(xlsx, temp.resolve("output"), TableFormat.CSV, false);
        assertEquals(2, result.targets().size());
        assertTrue(result.targets().stream().anyMatch(path -> path.getFileName().toString().contains("用户")));
        assertTrue(result.targets().stream().anyMatch(path -> path.getFileName().toString().contains("订单")));
        for (Path target : result.targets()) {
            assertTrue(Files.readString(target).contains("id"));
        }
    }

    @Test
    void handlesChineseTextAndBomInput() throws Exception {
        Path csv = temp.resolve("chinese.csv");
        Files.writeString(csv, "\uFEFF城市,人口\n杭州,1200\n上海,2400\n");
        TableWorkbook workbook = service.read(csv);
        assertEquals("杭州", workbook.sheets().get(0).rows().get(1).get(0));

        TableConversionResult result = service.convert(csv, temp.resolve("out"), TableFormat.XLSX, false);
        assertEquals(1, result.targets().size());
        assertTrue(result.preview().contains("杭州"));
    }
}
