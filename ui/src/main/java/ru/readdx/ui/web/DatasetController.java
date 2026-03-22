package ru.readdx.ui.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.readdx.ui.client.ApiException;
import ru.readdx.ui.client.ReadDxApiClient;
import ru.readdx.ui.client.dto.ChunkDto;
import ru.readdx.ui.client.dto.DatasetDto;
import ru.readdx.ui.client.dto.DatasetPageDto;
import ru.readdx.ui.config.ReadDxProperties;
import ru.readdx.ui.support.ViewFormatters;
import ru.readdx.ui.web.form.ImportForm;
import ru.readdx.ui.web.form.ProcessingForm;

import javax.servlet.http.HttpServletResponse;
import javax.validation.Valid;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Страницы работы с наборами данных: список, загрузка, просмотр профиля, удаление.
 *
 * @since 1.0
 */
@Controller
public class DatasetController {

    private static final Logger LOG = LoggerFactory.getLogger(DatasetController.class);

    /** Идентификатор набора — UUID; проверяем, чтобы не передавать в API мусор из адреса. */
    private static final Pattern UUID_PATTERN =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    static final String FLASH_SUCCESS = "flashSuccess";
    static final String FLASH_ERROR = "flashError";

    @Autowired
    private ReadDxApiClient apiClient;

    @Autowired
    private ReadDxProperties properties;

    @Autowired
    private ViewFormatters fmt;

    @GetMapping("/")
    public String root() {
        return "redirect:/datasets";
    }

    @GetMapping("/datasets")
    public String list(@RequestParam(value = "page", defaultValue = "0") int page,
                       @RequestParam(value = "status", required = false) String status,
                       Model model) {
        int pageSize = properties.getUi().getPageSize();
        int safePage = Math.max(0, page);
        try {
            DatasetPageDto datasets = apiClient.listDatasets(pageSize, safePage * pageSize, status);
            model.addAttribute("datasets", datasets);
        } catch (ApiException e) {
            // Список недоступен, но формы загрузки всё равно показываем
            model.addAttribute("datasets", new DatasetPageDto());
            model.addAttribute("listError", e.getMessage());
        }
        model.addAttribute("statusFilter", status);
        if (!model.containsAttribute("uploadForm")) {
            model.addAttribute("uploadForm", new ProcessingForm());
        }
        if (!model.containsAttribute("importForm")) {
            model.addAttribute("importForm", new ImportForm());
        }
        return "index";
    }

    @PostMapping("/datasets/upload")
    public String upload(@RequestParam(value = "file", required = false) MultipartFile file,
                         @Valid @ModelAttribute("uploadForm") ProcessingForm form,
                         BindingResult binding,
                         RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            redirect.addFlashAttribute(FLASH_ERROR, firstError(binding));
            return "redirect:/datasets";
        }
        if (file == null || file.isEmpty()) {
            redirect.addFlashAttribute(FLASH_ERROR, "Выберите непустой CSV-файл");
            return "redirect:/datasets";
        }
        LOG.info("Загрузка файла {} ({} байт)", file.getOriginalFilename(), file.getSize());
        try {
            DatasetDto dataset = apiClient.upload(file.getResource(), form.toOptions());
            redirect.addFlashAttribute(FLASH_SUCCESS,
                    "Файл «" + dataset.getOriginalName() + "» принят и поставлен в очередь на обработку");
            return "redirect:/datasets/" + dataset.getId();
        } catch (ApiException e) {
            redirect.addFlashAttribute(FLASH_ERROR, e.getMessage());
            return "redirect:/datasets";
        }
    }

    @PostMapping("/datasets/import")
    public String importFile(@Valid @ModelAttribute("importForm") ImportForm form,
                             BindingResult binding,
                             RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            redirect.addFlashAttribute(FLASH_ERROR, firstError(binding));
            return "redirect:/datasets";
        }
        try {
            DatasetDto dataset = apiClient.importFile(form.getPath().trim(), form.toOptions());
            redirect.addFlashAttribute(FLASH_SUCCESS,
                    "Файл «" + dataset.getOriginalName() + "» зарегистрирован и поставлен в очередь");
            return "redirect:/datasets/" + dataset.getId();
        } catch (ApiException e) {
            redirect.addFlashAttribute(FLASH_ERROR, e.getMessage());
            return "redirect:/datasets";
        }
    }

    @GetMapping("/datasets/{id}")
    public String view(@PathVariable("id") String id, Model model) {
        checkId(id);
        DatasetDto dataset = apiClient.getDataset(id);
        model.addAttribute("dataset", dataset);
        model.addAttribute("pollIntervalMs", properties.getUi().getPollIntervalMs());

        if (dataset.isCompleted()) {
            model.addAttribute("profile", apiClient.getProfile(id));
        }
        if (dataset.getChunkCount() != null && dataset.getChunkCount() > 0) {
            model.addAttribute("chunks", apiClient.getChunks(id));
        } else {
            model.addAttribute("chunks", Collections.<ChunkDto>emptyList());
        }
        return "dataset";
    }

    /**
     * Краткий статус для опроса со страницы набора (см. static/js/app.js).
     */
    @GetMapping(value = "/datasets/{id}/status", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public Map<String, Object> status(@PathVariable("id") String id) {
        checkId(id);
        DatasetDto dataset = apiClient.getDataset(id);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("status", dataset.getStatus());
        result.put("label", fmt.statusLabel(dataset.getStatus()));
        result.put("active", dataset.isActive());
        return result;
    }

    @PostMapping("/datasets/{id}/delete")
    public String delete(@PathVariable("id") String id, RedirectAttributes redirect) {
        checkId(id);
        try {
            apiClient.deleteDataset(id);
            redirect.addFlashAttribute(FLASH_SUCCESS, "Набор данных удалён");
            return "redirect:/datasets";
        } catch (ApiException e) {
            if (e.isNotFound()) {
                redirect.addFlashAttribute(FLASH_ERROR, "Набор данных уже удалён");
                return "redirect:/datasets";
            }
            redirect.addFlashAttribute(FLASH_ERROR, e.getMessage());
            return "redirect:/datasets/" + id;
        }
    }

    @GetMapping("/datasets/{id}/chunks/{index}")
    public void downloadChunk(@PathVariable("id") String id,
                              @PathVariable("index") int index,
                              HttpServletResponse response) throws IOException {
        checkId(id);
        // Сначала убеждаемся, что фрагмент существует: после начала записи
        // в ответ код ошибки уже не отправить
        ChunkDto chunk = findChunk(apiClient.getChunks(id), index);
        if (chunk == null) {
            throw new ApiException(404, "Фрагмент " + index + " не найден");
        }
        response.setContentType("text/csv;charset=UTF-8");
        response.setContentLengthLong(chunk.getByteSize());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + String.format("%s-chunk-%05d.csv", id, index) + "\"");
        apiClient.downloadChunk(id, index, response.getOutputStream());
    }

    private static ChunkDto findChunk(List<ChunkDto> chunks, int index) {
        if (chunks == null) {
            return null;
        }
        for (ChunkDto chunk : chunks) {
            if (chunk.getIndex() == index) {
                return chunk;
            }
        }
        return null;
    }

    private static void checkId(String id) {
        if (id == null || !UUID_PATTERN.matcher(id).matches()) {
            throw new ApiException(404, "Набор данных не найден");
        }
    }

    private static String firstError(BindingResult binding) {
        FieldError error = binding.getFieldError();
        if (error != null && error.getDefaultMessage() != null) {
            return error.getDefaultMessage();
        }
        return "Проверьте параметры формы";
    }
}
