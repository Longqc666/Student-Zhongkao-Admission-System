package com.zhongkao.admission.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhongkao.admission.web.dto.ImportRequest;
import com.zhongkao.admission.web.dto.ImportResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ImportCanonicalizationTest {
    @Autowired ImportService importService;
    @Autowired ObjectMapper objectMapper;

    @Test
    void 同一内容不同行序生成相同数据版本() throws Exception {
        ImportRequest original;
        try (InputStream input = getClass().getResourceAsStream("/s1.json")) {
            assertThat(input).isNotNull();
            original = objectMapper.readValue(input, ImportRequest.class);
        }
        ImportRequest reordered = new ImportRequest(
                original.source(), original.year(), original.g1(), original.delta(), original.l(),
                original.maxScore(),
                reverse(original.highSchoolsOrEmpty()), reverse(original.juniorSchoolsOrEmpty()),
                reverse(original.studentsOrEmpty()), reverse(original.plansOrEmpty()),
                reverse(original.qualificationsOrEmpty()), reverse(original.volunteersOrEmpty()));

        ImportResult first = importService.importData(original);
        ImportResult second = importService.importData(reordered);

        assertThat(second.dataVersion()).isEqualTo(first.dataVersion());
        assertThat(second.reused()).isTrue();
        assertThat(second.studentCount()).isEqualTo(first.studentCount());
    }

    private <T> List<T> reverse(List<T> rows) {
        List<T> copy = new ArrayList<>(rows);
        Collections.reverse(copy);
        return copy;
    }
}
