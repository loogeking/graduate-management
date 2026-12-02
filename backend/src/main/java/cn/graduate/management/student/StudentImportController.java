package cn.graduate.management.student;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.auth.CurrentUserService;
import cn.graduate.management.common.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/import-batches")
public class StudentImportController {

    private final StudentImportService studentImportService;
    private final CurrentUserService currentUserService;

    public StudentImportController(
            StudentImportService studentImportService,
            CurrentUserService currentUserService
    ) {
        this.studentImportService = studentImportService;
        this.currentUserService = currentUserService;
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<StudentImportService.ImportPreviewResult>> preview(
            @RequestPart("file") MultipartFile file,
            @RequestParam int admissionYear
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        StudentImportService.ImportPreviewResult result =
                studentImportService.preview(currentUser, file, admissionYear);
        if (!result.errors().isEmpty()) {
            return ResponseEntity.badRequest().body(
                    new ApiResponse<>(
                            "VALIDATION_FAILED",
                            "名册校验失败，请修正错误后重新上传",
                            result
                    )
            );
        }
        return ResponseEntity.ok(
                new ApiResponse<>("OK", "预览成功", result)
        );
    }

    @PostMapping(value = "/confirm", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<?>> confirm(
            @RequestPart("file") MultipartFile file,
            @RequestParam int admissionYear
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        StudentImportService.ImportOutcome outcome =
                studentImportService.confirm(currentUser, file, admissionYear);

        if (outcome.rejection() != null) {
            return ResponseEntity.badRequest().body(
                    new ApiResponse<>(
                            "VALIDATION_FAILED",
                            "名册校验失败，请修正错误后重新上传",
                            outcome.rejection()
                    )
            );
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(
                new ApiResponse<>("OK", "名册导入成功", outcome.result())
        );
    }
}