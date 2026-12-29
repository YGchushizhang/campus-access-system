package com.campus.access.service;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.ExcelWriter;
import com.alibaba.excel.write.metadata.WriteSheet;
import com.campus.access.common.BusinessException;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class ExcelService {

    public record SheetData(String sheetName, List<List<String>> head, List<List<Object>> rows) {
    }

    public void writeToResponse(HttpServletResponse response, String fileName, SheetData... sheets) {
        try {
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                    ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build().toString());
            OutputStream out = response.getOutputStream();
            writeWorkbook(out, sheets);
            out.flush();
        } catch (IOException e) {
            throw new BusinessException("文件生成失败：" + e.getMessage());
        }
    }

    public void writeToFile(File file, SheetData... sheets) {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (OutputStream out = java.nio.file.Files.newOutputStream(file.toPath())) {
            writeWorkbook(out, sheets);
        } catch (IOException e) {
            throw new BusinessException("文件写入失败：" + e.getMessage());
        }
    }

    private void writeWorkbook(OutputStream out, SheetData... sheets) {
        ExcelWriter writer = EasyExcel.write(out).autoCloseStream(false).build();
        try {
            int index = 0;
            for (SheetData s : sheets) {
                WriteSheet ws = EasyExcel.writerSheet(index++, s.sheetName()).head(s.head()).build();
                writer.write(s.rows() == null ? new ArrayList<>() : s.rows(), ws);
            }
        } finally {
            writer.finish();
        }
    }

    public static List<List<String>> head(String... names) {
        List<List<String>> head = new ArrayList<>();
        for (String n : names) {
            List<String> col = new ArrayList<>();
            col.add(n);
            head.add(col);
        }
        return head;
    }

    /**
     * 读取上传的 Excel(.xlsx/.xls) 或 CSV 文件，返回所有行（含表头行）。
     */
    public List<List<String>> readRows(InputStream in, String fileName) {
        String lower = fileName == null ? "" : fileName.toLowerCase();
        try {
            if (lower.endsWith(".csv")) {
                return readCsv(in);
            }
            List<Map<Integer, String>> raw = EasyExcel.read(in).sheet().headRowNumber(0).doReadSync();
            List<List<String>> rows = new ArrayList<>();
            for (Map<Integer, String> m : raw) {
                if (m == null || m.isEmpty()) {
                    rows.add(new ArrayList<>());
                    continue;
                }
                TreeMap<Integer, String> sorted = new TreeMap<>(m);
                int max = sorted.lastKey();
                List<String> row = new ArrayList<>();
                for (int i = 0; i <= max; i++) {
                    String v = sorted.get(i);
                    row.add(v == null ? "" : v.trim());
                }
                rows.add(row);
            }
            return rows;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("文件解析失败，请使用模板格式上传（xlsx/xls/csv）：" + e.getMessage());
        }
    }

    private List<List<String>> readCsv(InputStream in) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
            if (!rows.isEmpty() && line.isEmpty()) {
                continue;
            }
            rows.add(parseCsvLine(line));
        }
        return rows;
    }

    private List<String> parseCsvLine(String line) {
        List<String> cols = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuote = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuote) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else {
                        inQuote = false;
                    }
                } else {
                    cur.append(ch);
                }
            } else if (ch == '"') {
                inQuote = true;
            } else if (ch == ',') {
                cols.add(cur.toString().trim());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        cols.add(cur.toString().trim());
        return cols;
    }
}
