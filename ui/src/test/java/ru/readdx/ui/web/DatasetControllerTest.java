package ru.readdx.ui.web;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;
import ru.readdx.ui.client.ApiException;
import ru.readdx.ui.client.ProcessingOptions;
import ru.readdx.ui.client.ReadDxApiClient;
import ru.readdx.ui.client.dto.ChunkDto;
import ru.readdx.ui.client.dto.ColumnProfileDto;
import ru.readdx.ui.client.dto.DatasetDto;
import ru.readdx.ui.client.dto.DatasetPageDto;
import ru.readdx.ui.client.dto.DialectDto;
import ru.readdx.ui.client.dto.ProfileDto;
import ru.readdx.ui.support.ViewFormatters;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@RunWith(SpringRunner.class)
@WebMvcTest(DatasetController.class)
@Import(ViewFormatters.class)
public class DatasetControllerTest {

    private static final String ID = "0b8f2d4e-1111-4c4c-9c9c-000000000001";

    @Autowired
    private MockMvc mvc;

    @MockBean
    private ReadDxApiClient apiClient;

    @Test
    public void rendersListPage() throws Exception {
        DatasetPageDto page = new DatasetPageDto();
        page.setItems(Collections.singletonList(dataset("profiling")));
        page.setTotal(1);
        page.setLimit(20);
        when(apiClient.listDatasets(anyInt(), anyInt(), isNull())).thenReturn(page);

        mvc.perform(get("/datasets"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("клиенты.csv")))
                .andExpect(content().string(containsString("Профилирование")));
    }

    @Test
    public void listPageSurvivesUnavailableApi() throws Exception {
        when(apiClient.listDatasets(anyInt(), anyInt(), isNull()))
                .thenThrow(new ApiException(ApiException.STATUS_UNAVAILABLE, "Сервис профилирования недоступен"));

        mvc.perform(get("/datasets"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Сервис профилирования недоступен")))
                .andExpect(content().string(containsString("Загрузить и обработать")));
    }

    @Test
    public void rendersCompletedDatasetWithFullProfile() throws Exception {
        when(apiClient.getDataset(ID)).thenReturn(dataset("completed"));
        when(apiClient.getProfile(ID)).thenReturn(profile());
        ChunkDto chunk = new ChunkDto();
        chunk.setRowCount(500);
        chunk.setByteSize(2048);
        when(apiClient.getChunks(ID)).thenReturn(Collections.singletonList(chunk));

        mvc.perform(get("/datasets/" + ID))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Характеристики столбцов")))
                .andExpect(content().string(containsString("целочисленный")))
                .andExpect(content().string(containsString("дата и время")))
                .andExpect(content().string(containsString("(пустая строка)")))
                .andExpect(content().string(containsString("оценка по выборке")))
                .andExpect(content().string(containsString("скачать")));
    }

    @Test
    public void statusEndpointReturnsJson() throws Exception {
        when(apiClient.getDataset(ID)).thenReturn(dataset("splitting"));
        mvc.perform(get("/datasets/" + ID + "/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("splitting"))
                .andExpect(jsonPath("$.label").value("Сегментация"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    public void unknownDatasetGives404Page() throws Exception {
        when(apiClient.getDataset(ID)).thenThrow(new ApiException(404, "Набор данных не найден"));
        mvc.perform(get("/datasets/" + ID))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Набор данных не найден")));
        mvc.perform(get("/datasets/not-a-uuid")).andExpect(status().isNotFound());
    }

    @Test
    public void uploadForwardsFileAndOptions() throws Exception {
        when(apiClient.upload(any(Resource.class), any(ProcessingOptions.class))).thenReturn(dataset("pending"));

        MockMultipartFile file = new MockMultipartFile("file", "клиенты.csv", "text/csv", "a;b\n1;2\n".getBytes("UTF-8"));
        mvc.perform(multipart("/datasets/upload").file(file)
                .param("delimiter", "semicolon")
                .param("header", "yes")
                .param("chunkSizeMb", "16"))
                .andExpect(redirectedUrl("/datasets/" + ID))
                .andExpect(flash().attributeExists(DatasetController.FLASH_SUCCESS));

        verify(apiClient).upload(any(Resource.class), any(ProcessingOptions.class));
    }

    @Test
    public void uploadRejectsInvalidChunkSize() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "x.csv", "text/csv", "a\n".getBytes("UTF-8"));
        mvc.perform(multipart("/datasets/upload").file(file).param("chunkSizeMb", "0"))
                .andExpect(redirectedUrl("/datasets"))
                .andExpect(flash().attribute(DatasetController.FLASH_ERROR, "Размер фрагмента — от 1 МБ"));
    }

    @Test
    public void deleteShowsConflictMessage() throws Exception {
        org.mockito.Mockito.doThrow(new ApiException(409, "Нельзя удалить набор во время обработки"))
                .when(apiClient).deleteDataset(eq(ID));
        mvc.perform(post("/datasets/" + ID + "/delete"))
                .andExpect(redirectedUrl("/datasets/" + ID))
                .andExpect(flash().attribute(DatasetController.FLASH_ERROR, "Нельзя удалить набор во время обработки"));
    }

    // ------------------------------------------------------------------ тестовые данные

    private static DatasetDto dataset(String status) {
        DatasetDto dataset = new DatasetDto();
        dataset.setId(ID);
        dataset.setOriginalName("клиенты.csv");
        dataset.setSizeBytes(3L * 1024 * 1024 * 1024);
        dataset.setStatus(status);
        dataset.setChunkSizeMb(64);
        DialectDto dialect = new DialectDto();
        dialect.setEncoding("windows-1251");
        dialect.setDelimiter("\t");
        dialect.setQuoteChar("\"");
        dialect.setEscapeChar("\"");
        dialect.setHasHeader(Boolean.TRUE);
        dataset.setDialect(dialect);
        dataset.setColumnCount(3);
        dataset.setRowCount(500L);
        dataset.setIrregularRowCount(2L);
        dataset.setChunkCount(1);
        dataset.setSplitMillis(1500L);
        dataset.setProfileMillis(65000L);
        dataset.setCreatedAt(OffsetDateTime.parse("2019-03-01T10:20:30Z"));
        return dataset;
    }

    private static ProfileDto profile() {
        ColumnProfileDto id = column(0, "код", "integer");
        id.setKeyCandidate(true);
        ColumnProfileDto.Numeric numeric = new ColumnProfileDto.Numeric();
        numeric.setCount(500);
        numeric.setMin(1d);
        numeric.setMax(500d);
        numeric.setMean(250.5);
        numeric.setMedian(250.5);
        numeric.setMedianExact(Boolean.FALSE);
        numeric.setStddev(144.48);
        id.setNumeric(numeric);

        ColumnProfileDto date = column(1, "дата", "datetime");
        ColumnProfileDto.Datetime range = new ColumnProfileDto.Datetime();
        range.setMin("2019-03-01T00:00:00");
        range.setMax("2019-03-28T00:00:00");
        date.setDatetime(range);

        ColumnProfileDto name = column(2, "имя", "string");
        name.setTypeConfidence(1.0);
        ColumnProfileDto.Categorical categorical = new ColumnProfileDto.Categorical();
        ColumnProfileDto.TopValue empty = new ColumnProfileDto.TopValue();
        empty.setValue("");
        empty.setCount(10);
        ColumnProfileDto.TopValue ivan = new ColumnProfileDto.TopValue();
        ivan.setValue("Иван");
        ivan.setCount(4);
        categorical.setTopValues(Arrays.asList(empty, ivan));
        ColumnProfileDto.Length length = new ColumnProfileDto.Length();
        length.setMin(1);
        length.setMax(9);
        length.setMean(4.2);
        ColumnProfileDto.LengthBucket bucket = new ColumnProfileDto.LengthBucket();
        bucket.setFrom(4);
        bucket.setTo(7);
        bucket.setCount(14);
        length.setHistogram(Collections.singletonList(bucket));
        categorical.setLength(length);
        name.setCategorical(categorical);

        ProfileDto profile = new ProfileDto();
        profile.setDatasetId(ID);
        profile.setRowCount(500);
        profile.setColumnCount(3);
        profile.setKeyCandidates(Collections.singletonList("код"));
        profile.setColumns(Arrays.asList(id, date, name));
        return profile;
    }

    private static ColumnProfileDto column(int position, String name, String type) {
        ColumnProfileDto column = new ColumnProfileDto();
        column.setPosition(position);
        column.setName(name);
        column.setInferredType(type);
        column.setTypeConfidence(0.98);
        column.setTotalCount(500);
        Map<String, Long> counts = new LinkedHashMap<String, Long>();
        counts.put(type, 490L);
        counts.put("string", 10L);
        column.setTypeCounts(counts);
        ColumnProfileDto.Missing missing = new ColumnProfileDto.Missing();
        missing.setCount(5);
        missing.setRatio(0.01);
        column.setMissing(missing);
        ColumnProfileDto.Distinct distinct = new ColumnProfileDto.Distinct();
        distinct.setCount(490);
        distinct.setExact(true);
        column.setDistinct(distinct);
        return column;
    }
}
