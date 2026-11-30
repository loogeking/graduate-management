package cn.graduate.management.student;

import cn.graduate.management.common.BusinessException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 读取名册第一张工作表。列按表头名定位，不依赖列顺序，便于后续调整模板顺序。
 */
@Component
public class RosterParser {

    private static final List<String> REQUIRED_HEADERS = List.of(
            "学号", "密码", "姓名", "性别", "民族", "籍贯", "政治面貌",
            "学院编号", "专业编号", "入学届", "毕业日期"
    );

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("yyyy-M-d"),
            DateTimeFormatter.ofPattern("yyyy/M/d"),
            DateTimeFormatter.ofPattern("yyyy.M.d")
    );

    private final DataFormatter dataFormatter = new DataFormatter();

    public List<ParsedRow> parse(InputStream inputStream) {
        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> headerIndex = readHeader(sheet);
            return readRows(sheet, headerIndex);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_FAILED",
                    "无法读取该 Excel 文件，请确认文件是 .xlsx 格式且未损坏"
            );
        }
    }

    private Map<String, Integer> readHeader(Sheet sheet) {
        Row headerRow = sheet.getRow(sheet.getFirstRowNum());
        if (headerRow == null) {
            throw invalid("名册缺少表头行");
        }
        Map<String, Integer> headerIndex = new LinkedHashMap<>();
        for (Cell cell : headerRow) {
            if (cell.getCellType() != CellType.STRING) {
                continue;
            }
            String header = cell.getStringCellValue().strip();
            if (!header.isEmpty()) {
                headerIndex.putIfAbsent(header, cell.getColumnIndex());
            }
        }
        List<String> missing = REQUIRED_HEADERS.stream()
                .filter(header -> !headerIndex.containsKey(header))
                .toList();
        if (!missing.isEmpty()) {
            throw invalid("名册缺少必需的列：" + String.join("、", missing));
        }
        return headerIndex;
    }

    private List<ParsedRow> readRows(Sheet sheet, Map<String, Integer> headerIndex) {
        List<ParsedRow> rows = new ArrayList<>();
        int firstDataRow = sheet.getFirstRowNum() + 1;
        for (int rowIndex = firstDataRow; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            String studentNo = readText(row, headerIndex.get("学号"));
            String studentName = readText(row, headerIndex.get("姓名"));
            String collegeCode = readText(row, headerIndex.get("学院编号"));
            String majorCode = readText(row, headerIndex.get("专业编号"));
            Integer admissionYear = readInteger(row, headerIndex.get("入学届"));
            LocalDate graduationDate = readDate(row, headerIndex.get("毕业日期"));

            boolean blankRow = isBlank(studentNo)
                    && isBlank(studentName)
                    && isBlank(collegeCode)
                    && isBlank(majorCode)
                    && admissionYear == null
                    && graduationDate == null;
            if (blankRow) {
                continue;
            }

            rows.add(new ParsedRow(
                    rowIndex + 1,
                    studentNo,
                    readText(row, headerIndex.get("密码")),
                    studentName,
                    readText(row, headerIndex.get("性别")),
                    readText(row, headerIndex.get("民族")),
                    readText(row, headerIndex.get("籍贯")),
                    readText(row, headerIndex.get("政治面貌")),
                    readText(row, headerIndex.get("学院")),
                    collegeCode,
                    readText(row, headerIndex.get("专业")),
                    majorCode,
                    admissionYear,
                    graduationDate,
                    graduationDate == null
                            ? displayText(row, headerIndex.get("毕业日期"))
                            : graduationDate.toString()
            ));
        }
        return rows;
    }

    private String readText(Row row, Integer columnIndex) {
        Cell cell = cellAt(row, columnIndex);
        if (cell == null) {
            return null;
        }
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue().strip();
            case NUMERIC -> numberText(cell.getNumericCellValue());
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> formulaText(cell);
            default -> null;
        };
    }

    private String formulaText(Cell cell) {
        try {
            return cell.getStringCellValue().strip();
        } catch (IllegalStateException exception) {
            return numberText(cell.getNumericCellValue());
        }
    }

    private String displayText(Row row, Integer columnIndex) {
        Cell cell = cellAt(row, columnIndex);
        if (cell == null) {
            return null;
        }
        return dataFormatter.formatCellValue(cell).strip();
    }

    private Integer readInteger(Row row, Integer columnIndex) {
        Cell cell = cellAt(row, columnIndex);
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            double value = cell.getNumericCellValue();
            if (value == Math.rint(value)) {
                return (int) value;
            }
            return null;
        }
        String text = readText(row, columnIndex);
        if (isBlank(text)) {
            return null;
        }
        try {
            return Integer.valueOf(text.strip());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private LocalDate readDate(Row row, Integer columnIndex) {
        Cell cell = cellAt(row, columnIndex);
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(cell)) {
                return cell.getLocalDateTimeCellValue().toLocalDate();
            }
            try {
                return DateUtil.getJavaDate(cell.getNumericCellValue())
                        .toInstant()
                        .atZone(ZoneId.systemDefault())
                        .toLocalDate();
            } catch (RuntimeException exception) {
                return null;
            }
        }
        String text = readText(row, columnIndex);
        if (isBlank(text)) {
            return null;
        }
        for (DateTimeFormatter formatter : DATE_FORMATS) {
            try {
                return LocalDate.parse(text.strip(), formatter);
            } catch (DateTimeParseException ignored) {
                // 继续尝试下一个格式
            }
        }
        return null;
    }

    private Cell cellAt(Row row, Integer columnIndex) {
        if (columnIndex == null) {
            return null;
        }
        Cell cell = row.getCell(columnIndex);
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return null;
        }
        return cell;
    }

    private String numberText(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e15) {
            return BigDecimal.valueOf(value).toBigInteger().toString();
        }
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }

    public record ParsedRow(
            int rowNumber,
            String studentNo,
            String initialPassword,
            String studentName,
            String gender,
            String ethnicity,
            String nativePlace,
            String politicalStatus,
            String collegeName,
            String collegeCode,
            String majorName,
            String majorCode,
            Integer admissionYear,
            LocalDate graduationDate,
            String graduationDateText
    ) {
    }
}