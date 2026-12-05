# 当前去向只读接口（供 D 模块）

## 用途

D 模块（校友圈、综合查询、统计）通过 Spring 注入 `CurrentDestinationReader` 读取当前有效去向，不直接查询 `CURRENT_DESTINATION`，也不重复实现“只取未删除记录”的过滤逻辑。

## 接口

```java
public interface CurrentDestinationReader {

    CurrentDestinationData findActiveByStudentProfileId(Long studentProfileId);

    List<CurrentDestinationData> findActiveByStudentProfileIds(Collection<Long> studentProfileIds);
}
```

`CurrentDestinationData` 字段：

| 字段 | 说明 |
| --- | --- |
| `id` | 当前去向记录 id |
| `studentProfileId` | 学生档案内部 id |
| `destinationType` | `EMPLOYED`、`FURTHER_STUDY`、`UNEMPLOYED` |
| `employerOrSchool` | 就业单位或升学院校 |
| `studyMajor` | 升学专业 |
| `locationProvince` | 就业省份或升学省份 |
| `locationCity` | 就业城市或升学城市 |
| `employmentDate` | 就业日期 |
| `enrollmentDate` | 入学日期 |
| `sourceSubmissionId` | 来源申请；管理员直接维护时为空 |
| `deletedAt` | 逻辑删除时间；本接口只返回未删除记录，因此为 `null` |
| `createdAt` / `updatedAt` | 创建与更新时间 |

## 语义

- 只返回 `deleted_at IS NULL` 的当前去向；已被逻辑删除的记录不会返回。
- 单条不存在时返回 `null`；批量只返回有有效记录的学生，结果顺序不保证。
- 批量查询会去重并忽略 `null` 元素，空集合返回空列表；使用一条 SQL，避免 N+1。
- 本接口只读，不写库、不写审计，适合在查询和统计中直接调用。
- **不负责过滤已删除学生档案**：D 应先从有效毕业生档案（`STUDENT_PROFILE.deleted_at IS NULL`）出发，再传入档案 id；否则档案已删除但当前去向记录仍保留时可能被读到。
- 不做校友圈脱敏，脱敏阈值由 D 模块按学院、专业、毕业年份和去向类别自行计算。

## 使用示例

```java
// 分页或统计时先取有效毕业生档案 id
List<Long> profileIds = ...;

Map<Long, CurrentDestinationData> currentByStudent = reader
        .findActiveByStudentProfileIds(profileIds)
        .stream()
        .collect(Collectors.toMap(CurrentDestinationData::studentProfileId, Function.identity()));

CurrentDestinationData current = reader.findActiveByStudentProfileId(profileId);
```

没有当前去向的学生不会出现在批量结果中，调用方应把缺失视为“待确认”。

## 测试

`CurrentDestinationReadTest` 覆盖：

- 单条读取只返回有效记录；已逻辑删除、不存在、`null` 参数返回 `null`
- 批量读取只返回有效记录，重复 id 去重
- 空集合和 `null` 输入返回空列表
