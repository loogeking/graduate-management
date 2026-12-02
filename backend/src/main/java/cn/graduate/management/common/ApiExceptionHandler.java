package cn.graduate.management.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** 接口字段名到中文名的映射，用于拼出可读的字段校验提示。 */
    private static final Map<String, String> FIELD_LABELS = fieldLabels();

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(BusinessException exception) {
        return ResponseEntity.status(exception.status()).body(
                new ApiResponse<>(exception.code(), exception.getMessage(), null)
        );
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadCredentials(BadCredentialsException exception) {
        String message = hasText(exception.getMessage())
                ? exception.getMessage()
                : "认证失败或登录状态已失效";
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
                new ApiResponse<>("AUTHENTICATION_REQUIRED", message, null)
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<ValidationDetails>> handleValidation(
            MethodArgumentNotValidException exception
    ) {
        List<FieldIssue> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldIssue(error.getField(), error.getDefaultMessage()))
                .toList();

        String detail = errors.stream()
                .map(issue -> label(issue.field()) + "：" + issue.message())
                .collect(Collectors.joining("；"));

        return ResponseEntity.badRequest().body(
                new ApiResponse<>(
                        "VALIDATION_FAILED",
                        "请求字段校验失败 —— " + detail,
                        new ValidationDetails(errors)
                )
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadableRequest() {
        return ResponseEntity.badRequest().body(
                new ApiResponse<>("VALIDATION_FAILED", "请求内容格式错误，请检查字段类型与日期格式", null)
        );
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParameter(
            MissingServletRequestParameterException exception
    ) {
        return ResponseEntity.badRequest().body(
                new ApiResponse<>(
                        "VALIDATION_FAILED",
                        "缺少必需的参数：" + label(exception.getParameterName()),
                        null
                )
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(
            MethodArgumentTypeMismatchException exception
    ) {
        return ResponseEntity.badRequest().body(
                new ApiResponse<>(
                        "VALIDATION_FAILED",
                        "参数 " + label(exception.getName()) + " 格式不正确",
                        null
                )
        );
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException exception
    ) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(
                new ApiResponse<>(
                        "METHOD_NOT_ALLOWED",
                        "该接口不支持 " + exception.getMethod() + " 方法",
                        null
                )
        );
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResource(NoResourceFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
                new ApiResponse<>(
                        "RESOURCE_NOT_FOUND",
                        "接口不存在：/" + exception.getResourcePath(),
                        null
                )
        );
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleUploadTooLarge() {
        return ResponseEntity.badRequest().body(
                new ApiResponse<>(
                        "VALIDATION_FAILED",
                        "上传文件超过大小限制（默认最大 10MB），请检查文件",
                        null
                )
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(
                new ApiResponse<>(
                        "STATE_CONFLICT",
                        "数据与现有记录冲突（编号、名称或登录编号可能重复）",
                        null
                )
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpectedException(Exception exception) {
        logger.error("未处理的异常", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
                new ApiResponse<>(
                        "INTERNAL_ERROR",
                        "系统处理请求时出错，请稍后重试；如持续出现请联系管理员",
                        null
                )
        );
    }

    private static String label(String field) {
        return FIELD_LABELS.getOrDefault(field, field);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static Map<String, String> fieldLabels() {
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("loginNo", "登录编号");
        labels.put("password", "密码");
        labels.put("initialPassword", "初始密码");
        labels.put("collegeId", "学院");
        labels.put("collegeCode", "学院编号");
        labels.put("collegeName", "学院名称");
        labels.put("majorId", "专业");
        labels.put("majorCode", "专业编号");
        labels.put("majorName", "专业名称");
        labels.put("studentNo", "学号");
        labels.put("studentName", "姓名");
        labels.put("gender", "性别");
        labels.put("ethnicity", "民族");
        labels.put("nativePlace", "籍贯");
        labels.put("politicalStatus", "政治面貌");
        labels.put("admissionYear", "入学届");
        labels.put("graduationDate", "毕业日期");
        labels.put("enabled", "启用状态");
        labels.put("file", "名册文件");
        return labels;
    }
}