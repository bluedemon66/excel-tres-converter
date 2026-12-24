# Excel TRES Converter

用 Excel 批量编辑 Godot 的表格型 `.tres` 资源。工具将子资源按脚本类型展开为工作表，编辑后写回已有的 `.tres` 文件，保留资源 ID、脚本和根对象引用。

## 构建与运行

需要 JDK 17 和 Maven 3.9。在项目根目录执行以下命令，运行测试并启动桌面程序。

```sh
mvn verify
java -jar target/excel-tres-converter-0.1.0-app.jar
```

## 试一次往返转换

1. 复制[测试样例目录](src/test/resources/analysis/parser/godot)。在程序中选择「导出 Excel」，打开副本里的 `two-rows.tres`，保存为 `cards.xlsx`。
2. 在 `row_script` 工作表的第三行，将 `DisplayName` 从 `"Ember"` 改为 `"微光"`，保留英文双引号。保存并关闭工作簿。
3. 选择「导入到 TRES」，依次选中工作簿和刚才的资源副本。打开副本即可看到第一条记录的新名称。

其他脚本可通过「导入格式」登记字段类型和默认值。前两行存放字段名和类型，末尾的 `_head`、`_tail`、`_root` 工作表保存资源结构，编辑时请保留这些内容。

## 测试

`mvn test` 运行表格、解析器、字段格式和界面测试。`mvn verify` 还会运行[集成测试](src/test/java/analysis/parser/ConversionIT.java)，检查编辑后写回、引用保留和字符串转义。测试使用临时文件，只需 JDK 和 Maven。
