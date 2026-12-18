package com.fourdspace.admin.dto.system.role;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 角色导出/导入/模板行。
 *
 * @author 4dspace
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoleExcelRow {

    @ExcelProperty(value = "角色名称", index = 0)
    private String roleName;

    @ExcelProperty(value = "英文名称", index = 1)
    private String roleNameEn;

    @ExcelProperty(value = "角色编码", index = 2)
    private String roleCode;

    @ExcelProperty(value = "状态", index = 3)
    private String status;

    @ExcelProperty(value = "排序", index = 4)
    private String sortOrder;

    @ExcelProperty(value = "备注", index = 5)
    private String remark;
}
