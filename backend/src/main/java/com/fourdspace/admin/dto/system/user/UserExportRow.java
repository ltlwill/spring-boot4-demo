package com.fourdspace.admin.dto.system.user;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户导出/导入行（导出时不包含密码列）。
 *
 * @author 4dspace
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserExportRow {

    @ExcelProperty(value = "用户名", index = 0)
    private String username;

    @ExcelProperty(value = "昵称", index = 1)
    private String nickname;

    @ExcelProperty(value = "手机号", index = 2)
    private String phone;

    @ExcelProperty(value = "性别", index = 3)
    private String gender;

    @ExcelProperty(value = "邮箱", index = 4)
    private String email;

    @ExcelProperty(value = "状态", index = 5)
    private String status;

    @ExcelProperty(value = "备注", index = 6)
    private String remark;
}
