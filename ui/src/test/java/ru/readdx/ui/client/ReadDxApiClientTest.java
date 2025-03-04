package ru.readdx.ui.client;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import ru.readdx.ui.client.dto.ColumnProfileDto;
import ru.readdx.ui.client.dto.DatasetDto;
import ru.readdx.ui.client.dto.ProfileDto;
import ru.readdx.ui.config.RestClientConfig;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@RunWith(SpringRunner.class)
@SpringBootTest(properties = "readdx.api.base-url=http://api.test")
public class ReadDxApiClientTest {

    @Autowired
    private ReadDxApiClient client;

    @Autowired
    @Qualifier(RestClientConfig.API_REST_TEMPLATE)
    private RestTemplate restTemplate;

    private MockRestServiceServer server;

    @Before
    public void setUp() {
        server = MockRestServiceServer.bindTo(restTemplate).build();
    }

    @Test
    public void parsesSnakeCaseDatasetWithMicrosecondTimestamps() {
        server.expect(requestTo("http://api.test/datasets/0b8f2d4e-1111-4c4c-9c9c-000000000001"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{"
                        + "\"id\":\"0b8f2d4e-1111-4c4c-9c9c-000000000001\",\"original_name\":\"клиенты.csv\","
                        + "\"size_bytes\":1048576,\"status\":\"completed\",\"error\":null,\"chunk_size_mb\":64,"
                        + "\"options\":{\"delimiter\":\";\"},"
                        + "\"dialect\":{\"encoding\":\"windows-1251\",\"delimiter\":\";\",\"quote_char\":\"\\\"\","
                        + "\"escape_char\":\"\\\"\",\"has_header\":true},"
                        + "\"column_count\":5,\"row_count\":500,\"irregular_row_count\":0,\"chunk_count\":1,"
                        + "\"split_millis\":120,\"profile_millis\":340,"
                        + "\"created_at\":\"2019-03-01T10:20:30.123456Z\","
                        + "\"started_at\":\"2019-03-01T10:20:31.5+03:00\",\"finished_at\":null,"
                        + "\"unexpected_field\":1}", MediaType.APPLICATION_JSON));

        DatasetDto dataset = client.getDataset("0b8f2d4e-1111-4c4c-9c9c-000000000001");

        assertEquals("клиенты.csv", dataset.getOriginalName());
        assertEquals(1048576L, dataset.getSizeBytes());
        assertEquals("windows-1251", dataset.getDialect().getEncoding());
        assertTrue(dataset.getDialect().getHasHeader());
        assertEquals(Long.valueOf(500), dataset.getRowCount());
        assertEquals(";", dataset.getOptions().get("delimiter"));
        assertNotNull(dataset.getCreatedAt());
        assertNotNull(dataset.getStartedAt());
        assertNull(dataset.getFinishedAt());
        assertTrue(dataset.isCompleted());
        assertFalse(dataset.isActive());
        server.verify();
    }

    @Test
    public void parsesProfileSections() {
        server.expect(requestTo("http://api.test/datasets/x/profile"))
                .andRespond(withSuccess("{\"dataset_id\":\"x\",\"row_count\":3,\"column_count\":1,"
                        + "\"key_candidates\":[\"name\"],\"columns\":[{\"position\":0,\"name\":\"name\","
                        + "\"inferred_type\":\"string\",\"type_confidence\":1.0,\"type_counts\":{\"string\":3},"
                        + "\"total_count\":3,\"missing\":{\"count\":0,\"ratio\":0.0},"
                        + "\"distinct\":{\"count\":3,\"exact\":true},\"is_key_candidate\":true,"
                        + "\"numeric\":null,\"datetime\":null,\"categorical\":{\"top_values\":"
                        + "[{\"value\":\"a\",\"count\":1}],\"top_values_exact\":true,\"length\":{\"min\":1,"
                        + "\"max\":1,\"mean\":1.0,\"histogram\":[{\"from\":1,\"to\":1,\"count\":3}]}}}]}",
                        MediaType.APPLICATION_JSON));

        ProfileDto profile = client.getProfile("x");
        ColumnProfileDto column = profile.getColumns().get(0);
        assertTrue(column.isKeyCandidate());
        assertEquals(Long.valueOf(3), column.getTypeCounts().get("string"));
        assertEquals(1, column.getCategorical().getTopValues().size());
        assertEquals(1, column.getCategorical().getLength().getHistogram().get(0).getFrom());
        assertNull(column.getNumeric());
    }

    @Test
    public void translatesFastApiErrors() {
        server.expect(requestTo("http://api.test/datasets/import"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"path\":\"../x\",\"has_header\":false}"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"detail\":\"Путь выходит за пределы каталога импорта\"}"));

        ProcessingOptions options = new ProcessingOptions();
        options.setHasHeader(Boolean.FALSE);
        try {
            client.importFile("../x", options);
            fail("ожидалось ApiException");
        } catch (ApiException e) {
            assertEquals(403, e.getStatus());
            assertEquals("Путь выходит за пределы каталога импорта", e.getMessage());
        }
    }

    @Test
    public void extractsValidationErrors() {
        String detail = ReadDxApiClient.extractDetail(
                "{\"detail\":[{\"loc\":[\"body\",\"chunk_size_mb\"],\"msg\":\"слишком большое\"}]}");
        assertEquals("chunk_size_mb: слишком большое", detail);
        assertEquals("plain text", ReadDxApiClient.extractDetail("plain text"));
    }
}
