package com.fourdspace.admin.dto.system.dict;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 字典项导出/导入/模板行。
 *
 * @author 4dspace
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DictItemExcelRow {

    @ExcelProperty(value = "字典编码", index = 0)
    private String dictCode;

    @ExcelProperty(value = "字典项值", index = 1)
    private String itemValue;

    @ExcelProperty(value = "字典项标签", index = 2)
    private String itemLabel;

    @ExcelProperty(value = "英文标签", index = 3)
    private String itemLabelEn;

    @ExcelProperty(value = "标签样式", index = 4)
    private String tagType;

    @ExcelProperty(value = "状态", index = 5)
    private String status;

    @ExcelProperty(value = "排序", index = 6)
    private String sortOrder;
}
