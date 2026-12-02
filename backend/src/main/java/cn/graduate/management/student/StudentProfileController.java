package cn.graduate.management.student;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.auth.CurrentUserService;
import cn.graduate.management.common.ApiResponse;
import cn.graduate.management.common.PageData;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/student-profiles")
public class StudentProfileController {

    private final StudentProfileService studentProfileService;
    private final CurrentUserService currentUserService;

    public StudentProfileController(
            StudentProfileService studentProfileService,
            CurrentUserService currentUserService
    ) {
        this.studentProfileService = studentProfileService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public ApiResponse<PageData<StudentProfileService.StudentProfileData>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) Long collegeId,
            @RequestParam(required = false) Long majorId,
            @RequestParam(required = false) Integer admissionYear,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean includeDeleted
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        return new ApiResponse<>(
                "OK",
                "查询成功",
                studentProfileService.list(
                        currentUser,
                        page,
                        pageSize,
                        collegeId,
                        majorId,
                        admissionYear,
                        keyword,
                        includeDeleted
                )
        );
    }

    @GetMapping("/{id}")
    public ApiResponse<StudentProfileService.StudentProfileData> detail(@PathVariable Long id) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        return new ApiResponse<>(
                "OK",
                "查询成功",
                studentProfileService.findOne(currentUser, id)
        );
    }

    @PostMapping
    public ResponseEntity<ApiResponse<StudentProfileService.CreatedProfile>> create(
            @Valid @RequestBody CreateStudentProfileRequest request
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(
                new ApiResponse<>(
                        "OK",
                        "学生档案创建成功",
                        studentProfileService.create(currentUser, request)
                )
        );
    }

    @PatchMapping("/{id}")
    public ApiResponse<StudentProfileService.StudentProfileData> update(
            @PathVariable Long id,
            @Valid @RequestBody PatchStudentProfileRequest request
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        return new ApiResponse<>(
                "OK",
                "学生档案更新成功",
                studentProfileService.update(currentUser, id, request)
        );
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        studentProfileService.delete(currentUser, id);
        return new ApiResponse<>("OK", "学生档案已删除，对应账号已停用", null);
    }

    public record CreateStudentProfileRequest(
            @NotBlank(message = "学号不能为空")
            @Pattern(regexp = "^\\d{13}$", message = "学号必须是 13 位数字")
            String studentNo,
            @NotBlank(message = "姓名不能为空")
            @Size(min = 2, max = 20, message = "姓名长度必须为 2 至 20 个字符")
            @Pattern(
                    regexp = "^[\\u4e00-\\u9fa5]+(·[\\u4e00-\\u9fa5]+)*$",
                    message = "姓名只能包含汉字，可用「·」分隔少数民族姓名"
            )
            String studentName,
            @NotBlank(message = "性别不能为空")
            @Size(max = 20, message = "性别最多 20 个字符")
            String gender,
            @NotBlank(message = "民族不能为空")
            @Size(max = 50, message = "民族最多 50 个字符")
            String ethnicity,
            @NotBlank(message = "籍贯不能为空")
            @Size(max = 100, message = "籍贯最多 100 个字符")
            String nativePlace,
            @NotBlank(message = "政治面貌不能为空")
            @Size(max = 50, message = "政治面貌最多 50 个字符")
            String politicalStatus,
            @NotNull(message = "请选择学院")
            Long collegeId,
            @NotNull(message = "请选择专业")
            Long majorId,
            @NotNull(message = "入学届不能为空")
            @Min(value = 1900, message = "入学届不能早于 1900")
            @Max(value = 2100, message = "入学届不能晚于 2100")
            Integer admissionYear,
            @NotNull(message = "毕业日期不能为空")
            LocalDate graduationDate,
            @NotBlank(message = "初始密码不能为空")
            @Size(min = 8, max = 20, message = "初始密码长度必须为 8 至 20 个字符")
            String initialPassword
    ) {
    }

    public record PatchStudentProfileRequest(
            @Size(min = 2, max = 20, message = "姓名长度必须为 2 至 20 个字符")
            @Pattern(
                    regexp = "^[\\u4e00-\\u9fa5]+(·[\\u4e00-\\u9fa5]+)*$",
                    message = "姓名只能包含汉字，可用「·」分隔少数民族姓名"
            )
            String studentName,
            @Size(max = 20, message = "性别最多 20 个字符")
            @Pattern(regexp = ".*\\S.*", message = "性别不能只有空格")
            String gender,
            @Size(max = 50, message = "民族最多 50 个字符")
            @Pattern(regexp = ".*\\S.*", message = "民族不能只有空格")
            String ethnicity,
            @Size(max = 100, message = "籍贯最多 100 个字符")
            @Pattern(regexp = ".*\\S.*", message = "籍贯不能只有空格")
            String nativePlace,
            @Size(max = 50, message = "政治面貌最多 50 个字符")
            @Pattern(regexp = ".*\\S.*", message = "政治面貌不能只有空格")
            String politicalStatus,
            Long collegeId,
            Long majorId,
            @Min(value = 1900, message = "入学届不能早于 1900")
            @Max(value = 2100, message = "入学届不能晚于 2100")
            Integer admissionYear,
            LocalDate graduationDate
    ) {
        public boolean isEmpty() {
            return studentName == null
                    && gender == null
                    && ethnicity == null
                    && nativePlace == null
                    && politicalStatus == null
                    && collegeId == null
                    && majorId == null
                    && admissionYear == null
                    && graduationDate == null;
        }
    }
}