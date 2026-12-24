package io;
import java.nio.file.Path;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.JDialog;
import javax.swing.filechooser.FileNameExtensionFilter;

import analysis.schema.SchemaPool;
import logic.Core;

public class TransferDialogDemo {
    enum Operation { EXPORT_EXCEL, IMPORT_TRES }
    private Core core;
    public TransferDialogDemo() {
        core = new Core();
    }
    private static void chooseOperation() {
        while (true) {
            String[] options = {"导出 Excel", "导入到 TRES", "导入格式"};
            int choice = JOptionPane.showOptionDialog(
                    null, "请选择操作", "Excel / TRES 工具",
                    JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE,
                    null, options, options[0]);
            if (choice == JOptionPane.CLOSED_OPTION) return;

            if (choice == 2) {
                JDialog dialog = new JDialog((java.awt.Frame) null, "导入格式 / JSON 池", true);
                dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
                dialog.setContentPane(new SchemaImportPanel(SchemaPool.defaultPool()));
                dialog.pack();
                dialog.setLocationRelativeTo(null);
                dialog.setVisible(true);
                continue;
            }

            boolean exporting = choice == 0;
            Operation operation = exporting
                    ? Operation.EXPORT_EXCEL : Operation.IMPORT_TRES;

            Path src = choosePath(
                    exporting ? "选择源 TRES 文件" : "选择源 Excel 文件",
                    exporting ? "tres" : "xlsx", false);
            if (src == null) continue;

            Path dest = choosePath(
                    exporting ? "选择目标 Excel 保存位置" : "选择要更新的已有 TRES",
                    exporting ? "xlsx" : "tres", exporting);
            if (dest == null) continue;

            try {
                submitToLogic(operation, src, dest);
            } catch (RuntimeException error) {
                JOptionPane.showMessageDialog(null, error.getMessage(), "操作失败", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private static Path choosePath(String title, String extension, boolean save) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setFileFilter(new FileNameExtensionFilter(
                extension + " 文件", extension));
        chooser.setAcceptAllFileFilterUsed(false);

        int result = save
                ? chooser.showSaveDialog(null)
                : chooser.showOpenDialog(null);
        if (result != JFileChooser.APPROVE_OPTION) return null;

        return chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
    }

    private static void submitToLogic(Operation operation, Path src, Path dest) {
        switch (operation) {
            case EXPORT_EXCEL:
                new Core().createxcle(src.toString(), dest.toString());
                break;
            case IMPORT_TRES:
                new Core().wirtebacktres(src.toString(), dest.toString());
                break;
        }
        JOptionPane.showMessageDialog(null, "操作完成", "提示", JOptionPane.INFORMATION_MESSAGE);

    }
    public static void main(String[] args) {
        javax.swing.SwingUtilities.invokeLater(TransferDialogDemo::chooseOperation);
    }
}
