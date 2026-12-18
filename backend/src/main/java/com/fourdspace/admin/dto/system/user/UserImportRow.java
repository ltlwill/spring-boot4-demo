package com.fourdspace.admin.dto.system.user;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 用户导入/模板行：新增必须填写初始密码，更新忽略初始密码。
 *
 * @author 4dspace
 */
@Data
public class UserImportRow {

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

    @ExcelProperty(value = "部门编码", index = 5)
    private String deptCode;

    @ExcelProperty(value = "状态", index = 6)
    private String status;

    @ExcelProperty(value = "备注", index = 7)
    private String remark;

    @ExcelProperty(value = "初始密码", index = 8)
    private String password;
}
