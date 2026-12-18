package com.fourdspace.admin.dto.system.dict;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 字典类型导出/导入/模板行。
 *
 * @author 4dspace
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DictTypeExcelRow {

    @ExcelProperty(value = "字典编码", index = 0)
    private String dictCode;

    @ExcelProperty(value = "字典名称", index = 1)
    private String dictName;

    @ExcelProperty(value = "英文名称", index = 2)
    private String dictNameEn;

    @ExcelProperty(value = "状态", index = 3)
    private String status;

    @ExcelProperty(value = "排序", index = 4)
    private String sortOrder;

    @ExcelProperty(value = "备注", index = 5)
    private String remark;
}
