package cn.graduate.management.destination;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.auth.CurrentUserService;
import cn.graduate.management.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 学生本人去向：表单预校验、首次提交（PENDING）与本人申请记录。
 */
@RestController
@RequestMapping("/api/me")
public class MyDestinationController {

    private final DestinationFormService destinationFormService;
    private final DestinationSubmissionService destinationSubmissionService;
    private final CurrentDestinationService currentDestinationService;
    private final CurrentUserService currentUserService;

    public MyDestinationController(
            DestinationFormService destinationFormService,
            DestinationSubmissionService destinationSubmissionService,
            CurrentDestinationService currentDestinationService,
            CurrentUserService currentUserService
    ) {
        this.destinationFormService = destinationFormService;
        this.destinationSubmissionService = destinationSubmissionService;
        this.currentDestinationService = currentDestinationService;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/destination-submissions/validate")
    public ApiResponse<DestinationFormService.ValidatedDestination> validate(
            @Valid @RequestBody FormRequest request
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        DestinationFormService.ValidatedDestination destination =
                destinationFormService.validate(
                        currentUser,
                        request.destinationType(),
                        request.employerOrSchool(),
                        request.studyMajor(),
                        request.locationProvince(),
                        request.locationCity(),
                        request.employmentDate(),
                        request.enrollmentDate()
                );
        return new ApiResponse<>("OK", "校验通过", destination);
    }

    @PostMapping("/destination-submissions")
    public ResponseEntity<ApiResponse<DestinationSubmissionService.SubmissionData>> submit(
            @Valid @RequestBody FormRequest request
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        DestinationSubmissionService.SubmissionData submission =
                destinationSubmissionService.submit(
                        currentUser,
                        request.destinationType(),
                        request.employerOrSchool(),
                        request.studyMajor(),
                        request.locationProvince(),
                        request.locationCity(),
                        request.employmentDate(),
                        request.enrollmentDate()
                );
        return ResponseEntity.status(HttpStatus.CREATED).body(
                new ApiResponse<>("OK", "去向申请已提交，等待审核", submission)
        );
    }

    @GetMapping("/destination-submissions")
    public ApiResponse<List<DestinationSubmissionService.SubmissionData>> listMine() {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        return new ApiResponse<>(
                "OK",
                "查询成功",
                destinationSubmissionService.listMine(currentUser)
        );
    }

    @GetMapping("/current-destination")
    public ApiResponse<CurrentDestinationService.CurrentDestinationData> currentDestination() {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        return new ApiResponse<>(
                "OK",
                "查询成功",
                currentDestinationService.findActiveForStudent(currentUser)
        );
    }

    public record FormRequest(
            @NotBlank(message = "请选择去向类别")
            @Pattern(
                    regexp = "EMPLOYED|FURTHER_STUDY|UNEMPLOYED",
                    message = "去向类别只能是 EMPLOYED、FURTHER_STUDY 或 UNEMPLOYED"
            )
            String destinationType,
            @Size(max = 200, message = "就业单位或升学院校最多 200 个字符")
            String employerOrSchool,
            @Size(max = 100, message = "升学专业最多 100 个字符")
            String studyMajor,
            @Size(max = 50, message = "省份名称最多 50 个字符")
            String locationProvince,
            @Size(max = 50, message = "城市名称最多 50 个字符")
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate
    ) {
    }
}
