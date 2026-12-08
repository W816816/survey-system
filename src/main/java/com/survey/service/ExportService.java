package com.survey.service;

import com.survey.common.AdminScope;
import com.survey.common.Constants;
import com.survey.common.CsvUtil;
import com.survey.mapper.AdminSheetMapper;
import com.survey.model.do_.Question;
import com.survey.model.do_.QuestionOption;
import com.survey.model.vo.AdminSheetVO;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 答卷 CSV 导出（方案 §4.7 / §6.2；验收 DM-14、DM-20 CSV 部分）。
 *
 * <p>口径固化在这里，前端不参与拼表：
 * <ul>
 *   <li>UTF-8 <b>带 BOM</b>（Excel 直接双击不乱码）；</li>
 *   <li>一行一份答卷，列顺序：答卷ID、提交人、提交时间、耗时(秒)、题1、题2…（题按 sort_order）；</li>
 *   <li>多选用 {@code "; "} 拼接且按 option.sort_order；填空题给原文；未作答留空；</li>
 *   <li>RFC 4180 转义（含逗号/引号/换行的字段整体加引号）；</li>
 *   <li>文件名 {@code 答卷_问卷标题_yyyyMMddHHmm.csv}，响应头用 RFC 5987 的 {@code filename*=}。</li>
 * </ul>
 */
@Service
public class ExportService {

    /** 导出上限：单次最多 1 万份答卷，避免一次生成过大文件（课程作业量级远低于此）。 */
    private static final int MAX_EXPORT_ROWS = 10000;

    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmm");

    private final AdminSheetMapper sheets;
    private final AdminSurveyService surveyService;

    public ExportService(AdminSheetMapper sheets, AdminSurveyService surveyService) {
        this.sheets = sheets;
        this.surveyService = surveyService;
    }

    /** 导出结果：文件名（中文原文）+ CSV 全文（已含 BOM）。 */
    public static final class Export {
        private final String fileName;
        private final String content;

        Export(String fileName, String content) {
            this.fileName = fileName;
            this.content = content;
        }

        public String getFileName() {
            return fileName;
        }

        public String getContent() {
            return content;
        }
    }

    /** DM-14：导出某问卷的全部答卷；MINE 越权 → 40401（由 require 抛出）。 */
    public Export exportCsv(AdminScope scope, long uid, long surveyId) {
        String title = surveyService.require(scope, uid, surveyId).getTitle();
        List<AdminSheetVO> rows = sheets.list(surveyId, null, null, MAX_EXPORT_ROWS, 0);
        List<Question> questions = sheets.listExportQuestions(surveyId);

        List<Long> questionIds = new ArrayList<>();
        for (Question question : questions) {
            questionIds.add(question.getId());
        }
        Map<Long, List<QuestionOption>> optionsByQuestion = sheets.listExportOptions(questionIds);
        Map<Long, Map<Long, List<Long>>> chosenBySheet = sheets.chosenBySheet(surveyId);
        Map<Long, Map<Long, String>> textBySheet = sheets.textBySheet(surveyId);

        StringBuilder csv = new StringBuilder(CsvUtil.BOM);
        List<String> header = new ArrayList<>();
        header.add("答卷ID");
        header.add("提交人");
        header.add("提交时间");
        header.add("耗时(秒)");
        for (int index = 0; index < questions.size(); index++) {
            // 表头带题号，Excel 里能直接对上问卷页面（题号按呈现顺序）
            header.add("第" + (index + 1) + "题 " + safe(questions.get(index).getTitle()));
        }
        csv.append(CsvUtil.row(header.toArray(new String[0])));

        for (AdminSheetVO row : rows) {
            List<String> cells = new ArrayList<>();
            cells.add(String.valueOf(row.getSheetId()));
            cells.add(safe(row.getSubmitterName()));
            cells.add(safe(row.getSubmitTime()));
            cells.add(row.getDurationSec() == null ? "" : String.valueOf(row.getDurationSec()));
            Map<Long, List<Long>> chosen = chosenBySheet.getOrDefault(row.getSheetId(),
                    java.util.Collections.<Long, List<Long>>emptyMap());
            Map<Long, String> texts = textBySheet.getOrDefault(row.getSheetId(),
                    java.util.Collections.<Long, String>emptyMap());
            for (Question question : questions) {
                if (question.getType() == Constants.Q_TYPE_TEXT) {
                    cells.add(safe(texts.get(question.getId())));
                } else {
                    cells.add(joinOptions(optionsByQuestion.get(question.getId()),
                            chosen.get(question.getId())));
                }
            }
            csv.append(CsvUtil.row(cells.toArray(new String[0])));
        }
        // 文件名时间用项目统一时区 Asia/Shanghai（§4.7；主机时区是 UTC+9，不能取系统默认）
        return new Export("答卷_" + title + "_"
                + ZonedDateTime.now(ZoneId.of(Constants.APP_TIME_ZONE)).format(FILE_TIME) + ".csv",
                csv.toString());
    }

    /** 多选按 option.sort_order 拼接为 "; "；选中集合为空则留空（未作答）。 */
    private String joinOptions(List<QuestionOption> options, Collection<Long> chosenIds) {
        if (options == null || options.isEmpty() || chosenIds == null || chosenIds.isEmpty()) {
            return "";
        }
        StringBuilder joined = new StringBuilder();
        // options 已按 sort_order 排好（SQL ORDER BY），顺序即问卷呈现顺序
        for (QuestionOption option : options) {
            if (!chosenIds.contains(option.getId())) {
                continue;
            }
            if (joined.length() > 0) {
                joined.append("; ");
            }
            joined.append(option.getContent());
        }
        return joined.toString();
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    /** RFC 5987 的 filename* 值：UTF-8 百分号编码 + 少量字符保留字面。 */
    public static String encodeFileName(String fileName) {
        StringBuilder encoded = new StringBuilder();
        for (byte b : fileName.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            int value = b & 0xFF;
            if ((value >= 'A' && value <= 'Z') || (value >= 'a' && value <= 'z')
                    || (value >= '0' && value <= '9') || value == '-' || value == '_'
                    || value == '.' || value == '~') {
                encoded.append((char) value);
            } else {
                encoded.append('%').append(String.format("%02X", value));
            }
        }
        return "UTF-8''" + encoded;
    }
}
