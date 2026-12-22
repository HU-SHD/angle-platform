package com.angleplatform.core.table;

import com.angleplatform.util.FormatUtil;
import com.angleplatform.util.PathUtil;
import com.angleplatform.util.TextIO;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.CellValue;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * CSV / Excel / TXT 表格互转。
 *
 * <p>CSV 与 TXT 都被视为分隔文本：CSV 默认逗号，TXT 默认制表符；
 * 输入时会根据前几行自动识别逗号、制表符、分号或竖线。
 * Excel 支持读取 .xlsx 与 .xls，统一输出 .xlsx。
 */
public final class TableService {

    private static final long MAX_FILE_BYTES = 50L * 1024 * 1024;
    private static final int MAX_ROWS = 100_000;
    private static final int MAX_COLUMNS = 500;
    private static final int MAX_SHEETS = 100;
    private static final int PREVIEW_ROWS = 25;
    private static final int PREVIEW_COLUMNS = 10;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public TableWorkbook read(Path source) throws IOException, TableException {
        Path file = validateSource(source);
        TableFormat format = TableFormat.fromPath(file)
                .orElseThrow(() -> new TableException(
                        "不支持的表格格式，仅支持 csv / xlsx / xls / txt / tsv：" + file.getFileName()));
        if (format.isExcel()) {
            return readExcel(file);
        }
        TextIO.TextFile textFile = TextIO.read(file, MAX_FILE_BYTES);
        char fallback = format == TableFormat.TXT ? '\t' : ',';
        DelimitedText.Parsed parsed = DelimitedText.parseWithDetection(textFile.text(), fallback);
        List<List<String>> rows = normalizeRows(parsed.rows());
        String base = stripExtension(file.getFileName().toString());
        return TableWorkbook.of(base, rows);
    }

    public TableConversionResult convert(Path source, Path outputDir, TableFormat target, boolean overwrite)
            throws IOException, TableException {
        if (target == null) {
            throw new TableException("请选择目标格式");
        }
        if (!TableFormat.targets().contains(target)) {
            throw new TableException("目标格式仅支持 CSV / XLSX / TXT");
        }
        Path file = validateSource(source);
        TableFormat sourceFormat = TableFormat.fromPath(file)
                .orElseThrow(() -> new TableException("不支持的表格格式：" + file.getFileName()));
        Path outDir = outputDir == null ? file.getParent() : outputDir.toAbsolutePath().normalize();
        if (outDir == null) {
            throw new TableException("无法确定输出目录");
        }
        if (Files.exists(outDir) && !Files.isDirectory(outDir)) {
            throw new TableException("输出路径不是目录：" + outDir);
        }
        Files.createDirectories(outDir);

        TableWorkbook workbook = read(file);
        if (workbook.sheets().isEmpty()) {
            throw new TableException("源文件中没有可读取的工作表");
        }
        String base = stripExtension(file.getFileName().toString());
        if (base.isBlank()) {
            base = "table";
        }
        String baseName = base;
        Set<Path> used = new HashSet<>();
        List<Path> targets = new ArrayList<>();
        List<String> sheetNames = workbook.sheets().stream().map(TableSheet::name).toList();

        if (target == TableFormat.XLSX) {
            Path targetPath = uniqueTarget(outDir, baseName + ".xlsx", file, overwrite, used);
            writeWorkbook(workbook, targetPath, overwrite);
            targets.add(targetPath);
        } else {
            List<TableSheet> sheets = workbook.sheets();
            boolean multiple = sheets.size() > 1;
            for (TableSheet sheet : sheets) {
                String suffix = multiple ? "-" + safeFilePart(sheet.name()) : "";
                Path targetPath = uniqueTarget(outDir, baseName + suffix + "." + target.extension(),
                        file, overwrite, used);
                List<List<String>> rows = sheet.paddedRows();
                String content = target == TableFormat.CSV
                        ? DelimitedText.writeCsv(rows)
                        : DelimitedText.writeTxt(rows);
                PathUtil.writeUtf8(targetPath, content, overwrite);
                targets.add(targetPath);
            }
        }

        long bytes = 0;
        for (Path targetPath : targets) {
            try {
                bytes += Files.size(targetPath);
            } catch (IOException ignored) {
                // 单个文件大小统计失败不影响转换结果。
            }
        }
        String encoding = sourceFormat.isExcel() ? "Excel (binary)" : "UTF-8 / GB18030";
        return new TableConversionResult(file, sourceFormat, target, targets, sheetNames, bytes,
                encoding, preview(workbook.sheets().get(0)));
    }

    public TableWorkbook readExcel(Path file) throws IOException, TableException {
        try (InputStream input = Files.newInputStream(file);
             Workbook workbook = WorkbookFactory.create(input)) {
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            List<TableSheet> sheets = new ArrayList<>();
            int sheetCount = Math.min(workbook.getNumberOfSheets(), MAX_SHEETS);
            for (int s = 0; s < sheetCount; s++) {
                Sheet sheet = workbook.getSheetAt(s);
                String name = sheet.getSheetName();
                int lastRow = sheet.getLastRowNum();
                if (lastRow < 0) {
                    sheets.add(new TableSheet(name, List.of()));
                    continue;
                }
                if (lastRow + 1 > MAX_ROWS) {
                    throw new TableException("工作表 “" + name + "” 行数超过 "
                            + MAX_ROWS + " 行上限");
                }
                int maxColumns = 0;
                for (int r = 0; r <= lastRow; r++) {
                    Row row = sheet.getRow(r);
                    if (row != null && row.getLastCellNum() > 0) {
                        maxColumns = Math.max(maxColumns, Math.min(row.getLastCellNum(), MAX_COLUMNS));
                    }
                }
                List<List<String>> rows = new ArrayList<>();
                for (int r = 0; r <= lastRow; r++) {
                    Row row = sheet.getRow(r);
                    List<String> cells = new ArrayList<>(Math.max(1, maxColumns));
                    for (int c = 0; c < maxColumns; c++) {
                        Cell cell = row == null ? null
                                : row.getCell(c, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
                        cells.add(cellText(cell, evaluator));
                    }
                    rows.add(cells);
                }
                sheets.add(new TableSheet(name, normalizeRows(rows)));
            }
            return new TableWorkbook(sheets);
        } catch (EncryptedDocumentException ex) {
            throw new TableException("Excel 文件已加密，暂不支持读取密码保护的工作簿", ex);
        } catch (IOException ex) {
            throw new TableException("读取 Excel 失败：" + ex.getMessage(), ex);
        }
    }

    public void writeWorkbook(TableWorkbook workbook, Path target, boolean overwrite)
            throws IOException {
        Path absolute = target.toAbsolutePath().normalize();
        Path parent = absolute.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = Files.createTempFile(parent == null ? Path.of(".") : parent,
                ".angle-table-", ".xlsx");
        try {
            try (XSSFWorkbook output = new XSSFWorkbook()) {
                XSSFCellStyle headerStyle = createHeaderStyle(output);
                Set<String> sheetNames = new LinkedHashSet<>();
                List<TableSheet> sheets = workbook.sheets().isEmpty()
                        ? List.of(new TableSheet("Sheet1", List.of()))
                        : workbook.sheets();
                for (TableSheet table : sheets) {
                    String sheetName = uniqueSheetName(sheetNames, table.name());
                    XSSFSheet sheet = output.createSheet(sheetName);
                    List<List<String>> rows = table.paddedRows();
                    int maxColumns = 0;
                    for (int r = 0; r < rows.size(); r++) {
                        List<String> values = rows.get(r);
                        Row row = sheet.createRow(r);
                        for (int c = 0; c < values.size(); c++) {
                            Cell cell = row.createCell(c, CellType.STRING);
                            cell.setCellValue(values.get(c) == null ? "" : values.get(c));
                            if (r == 0) {
                                cell.setCellStyle(headerStyle);
                            }
                            maxColumns = Math.max(maxColumns, c + 1);
                        }
                    }
                    if (rows.size() > 0) {
                        sheet.createFreezePane(0, 1);
                        if (maxColumns > 0) {
                            sheet.setAutoFilter(new CellRangeAddress(0, rows.size() - 1, 0, maxColumns - 1));
                        }
                    }
                    for (int c = 0; c < Math.min(maxColumns, 100); c++) {
                        int width = 10;
                        for (List<String> row : rows) {
                            if (c < row.size()) {
                                width = Math.max(width, Math.min(50, displayWidth(row.get(c)) + 2));
                            }
                        }
                        sheet.setColumnWidth(c, width * 256);
                    }
                }
                try (OutputStream stream = Files.newOutputStream(temp)) {
                    output.write(stream);
                }
            }
            move(temp, absolute, overwrite);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private Path validateSource(Path source) throws IOException, TableException {
        if (source == null) {
            throw new TableException("请选择源文件");
        }
        Path file = source.toAbsolutePath().normalize();
        if (!Files.isRegularFile(file)) {
            throw new TableException("源文件不存在或不是普通文件：" + file);
        }
        if (Files.size(file) > MAX_FILE_BYTES) {
            throw new TableException("文件过大（" + FormatUtil.fileSize(Files.size(file))
                    + "），表格转换上限为 " + FormatUtil.fileSize(MAX_FILE_BYTES));
        }
        return file;
    }

    private Path uniqueTarget(Path outDir, String fileName, Path source, boolean overwrite,
                              Set<Path> used) {
        Path target = outDir.resolve(fileName).normalize();
        if (target.equals(source)) {
            target = outDir.resolve(stripExtension(fileName) + "-converted."
                    + extensionOf(fileName)).normalize();
        }
        if (!overwrite) {
            target = PathUtil.uniqueFile(target);
        }
        while (used.contains(target)) {
            target = PathUtil.uniqueFile(target);
        }
        used.add(target);
        return target;
    }

    private void move(Path temp, Path target, boolean overwrite) throws IOException {
        if (overwrite) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        } else {
            try {
                Files.move(temp, target);
            } catch (java.nio.file.FileAlreadyExistsException ex) {
                throw new IOException("目标文件已存在：" + target, ex);
            }
        }
    }

    private XSSFCellStyle createHeaderStyle(XSSFWorkbook workbook) {
        XSSFCellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        XSSFFont font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private String cellText(Cell cell, FormulaEvaluator evaluator) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            try {
                CellValue value = evaluator.evaluate(cell);
                return value == null ? "" : cellValueText(cell, value);
            } catch (RuntimeException ex) {
                String formula = cell.getCellFormula();
                return formula == null ? "" : "=" + formula;
            }
        }
        return switch (type) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> numericText(cell, cell.getNumericCellValue());
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case ERROR -> FormulaError.forInt(cell.getErrorCellValue()).getString();
            case BLANK, _NONE -> "";
            default -> "";
        };
    }

    private String cellValueText(Cell cell, CellValue value) {
        return switch (value.getCellType()) {
            case STRING -> value.getStringValue();
            case NUMERIC -> numericText(cell, value.getNumberValue());
            case BOOLEAN -> String.valueOf(value.getBooleanValue());
            case ERROR -> FormulaError.forInt(value.getErrorValue()).getString();
            default -> "";
        };
    }

    private String numericText(Cell cell, double number) {
        if (cell != null && DateUtil.isCellDateFormatted(cell)) {
            LocalDateTime dateTime = DateUtil.getJavaDate(number).toInstant()
                    .atZone(ZoneId.systemDefault()).toLocalDateTime();
            return dateTime.toLocalTime().equals(LocalTime.MIDNIGHT)
                    ? dateTime.format(DATE)
                    : dateTime.format(DATE_TIME);
        }
        return BigDecimal.valueOf(number).stripTrailingZeros().toPlainString();
    }

    private List<List<String>> normalizeRows(List<List<String>> rows) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        int lastNonEmptyRow = -1;
        int lastNonEmptyColumn = -1;
        for (int r = 0; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            for (int c = 0; c < row.size(); c++) {
                if (row.get(c) != null && !row.get(c).isEmpty()) {
                    lastNonEmptyRow = r;
                    lastNonEmptyColumn = Math.max(lastNonEmptyColumn, c);
                }
            }
        }
        if (lastNonEmptyRow < 0) {
            return List.of();
        }
        List<List<String>> result = new ArrayList<>(lastNonEmptyRow + 1);
        for (int r = 0; r <= lastNonEmptyRow; r++) {
            List<String> source = rows.get(r);
            List<String> row = new ArrayList<>(lastNonEmptyColumn + 1);
            for (int c = 0; c <= lastNonEmptyColumn; c++) {
                row.add(c < source.size() && source.get(c) != null ? source.get(c) : "");
            }
            result.add(row);
        }
        return result;
    }

    private String preview(TableSheet sheet) {
        List<List<String>> rows = sheet.paddedRows();
        StringBuilder out = new StringBuilder();
        int limitRows = Math.min(PREVIEW_ROWS, rows.size());
        int limitCols = Math.min(PREVIEW_COLUMNS, sheet.columnCount());
        for (int r = 0; r < limitRows; r++) {
            List<String> row = rows.get(r);
            for (int c = 0; c < limitCols; c++) {
                if (c > 0) {
                    out.append("  |  ");
                }
                String cell = row.get(c);
                out.append(FormatUtil.oneLine(cell, 60));
            }
            out.append('\n');
        }
        if (rows.size() > limitRows || sheet.columnCount() > limitCols) {
            out.append("… 预览已截断（完整内容见导出文件）\n");
        }
        return out.toString();
    }

    private static String uniqueSheetName(Set<String> used, String raw) {
        String base = raw == null ? "Sheet" : raw.replaceAll("[\\\\/?*\\[\\]:]", "-");
        base = base.trim();
        if (base.isEmpty()) {
            base = "Sheet";
        }
        if (base.length() > 31) {
            base = base.substring(0, 31);
        }
        String candidate = base;
        int index = 2;
        while (used.contains(candidate.toLowerCase(Locale.ROOT))) {
            String suffix = "-" + index++;
            candidate = base.length() + suffix.length() > 31
                    ? base.substring(0, 31 - suffix.length()) + suffix
                    : base + suffix;
        }
        used.add(candidate.toLowerCase(Locale.ROOT));
        return candidate;
    }

    private static String safeFilePart(String value) {
        String result = value == null ? "sheet" : value.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "-");
        result = result.trim();
        if (result.isEmpty()) {
            result = "sheet";
        }
        return result.length() > 40 ? result.substring(0, 40) : result;
    }

    private static int displayWidth(String value) {
        if (value == null) {
            return 0;
        }
        int width = 0;
        for (int i = 0; i < value.length(); i++) {
            width += value.charAt(i) > 0x2E80 ? 2 : 1;
        }
        return width;
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    private static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 ? fileName.substring(dot + 1) : "";
    }
}
