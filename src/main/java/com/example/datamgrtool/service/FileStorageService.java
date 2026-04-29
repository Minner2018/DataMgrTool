package com.example.datamgrtool.service;

import com.example.datamgrtool.config.StorageProperties;
import com.example.datamgrtool.exception.NotFoundException;
import com.example.datamgrtool.model.ExcelFileMetadata;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@Service
public class FileStorageService {

    private final ObjectMapper objectMapper;
    private final Path storageRoot;
    private final Path uploadsPath;
    private final Path metadataPath;
    private final Path exportsPath;

    public FileStorageService(ObjectMapper objectMapper, StorageProperties storageProperties) {
        this.objectMapper = objectMapper;
        this.storageRoot = Path.of(storageProperties.getStorageRoot()).toAbsolutePath().normalize();
        this.uploadsPath = storageRoot.resolve("uploads");
        this.metadataPath = storageRoot.resolve("metadata");
        this.exportsPath = storageRoot.resolve("exports");
        initializeStorage();
    }

    // 保存原始上传文件并创建最初始的文件级元数据，后续工作表配置再由业务层补齐。
    public ExcelFileMetadata saveUpload(MultipartFile file, ExcelParser.ParsedWorkbook parsedWorkbook) {
        String fileId = UUID.randomUUID().toString();
        String extension = getExtension(file.getOriginalFilename());
        String storedFilename = fileId + extension;
        Path targetFile = uploadsPath.resolve(storedFilename);

        try (InputStream inputStream = file.getInputStream()) {
            Files.copy(inputStream, targetFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("保存上传文件失败: " + ex.getMessage(), ex);
        }

        ExcelFileMetadata metadata = new ExcelFileMetadata();
        metadata.setId(fileId);
        metadata.setOriginalFilename(StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : storedFilename);
        metadata.setStoredFilename(storedFilename);
        metadata.setUploadedAt(OffsetDateTime.now().toString());
        metadata.setDefaultSheetName(parsedWorkbook.sheets().isEmpty() ? "" : parsedWorkbook.sheets().get(0).sheetName());

        saveMetadata(metadata);
        return metadata;
    }

    public void saveMetadata(ExcelFileMetadata metadata) {
        Path targetFile = metadataPath.resolve(metadata.getId() + ".json");
        try {
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(targetFile.toFile(), metadata);
        } catch (JacksonException ex) {
            throw new IllegalStateException("保存元数据失败: " + ex.getMessage(), ex);
        }
    }

    // 读取全部元数据文件并按上传时间倒序返回，供侧边栏文件列表展示。
    public List<ExcelFileMetadata> readAllMetadata() {
        try {
            if (Files.notExists(metadataPath)) {
                return List.of();
            }
            List<ExcelFileMetadata> results = new ArrayList<>();
            try (Stream<Path> stream = Files.list(metadataPath)) {
                stream.filter(path -> path.getFileName().toString().endsWith(".json"))
                        .forEach(path -> results.add(readMetadata(path)));
            }
            results.sort(Comparator.comparing(ExcelFileMetadata::getUploadedAt,
                    Comparator.nullsLast(Comparator.naturalOrder())).reversed());
            return results;
        } catch (IOException ex) {
            throw new IllegalStateException("读取元数据失败: " + ex.getMessage(), ex);
        }
    }

    public ExcelFileMetadata readMetadataById(String fileId) {
        Path targetFile = metadataPath.resolve(fileId + ".json");
        if (Files.notExists(targetFile)) {
            throw new NotFoundException("未找到文件: " + fileId);
        }
        return readMetadata(targetFile);
    }

    public Path resolveUploadPath(String storedFilename) {
        Path target = uploadsPath.resolve(storedFilename);
        if (Files.notExists(target)) {
            throw new NotFoundException("上传文件不存在: " + storedFilename);
        }
        return target;
    }

    public Path writeExport(String fileId, String content) {
        Path targetFile = exportsPath.resolve(fileId + ".json");
        try {
            Files.writeString(targetFile, content);
            return targetFile;
        } catch (IOException ex) {
            throw new IllegalStateException("写出 JSON 文件失败: " + ex.getMessage(), ex);
        }
    }

    // 删除某个 Excel 关联的上传文件、元数据和历史导出结果，保持存储目录一致。
    public void deleteFile(ExcelFileMetadata metadata) {
        Path uploadFile = uploadsPath.resolve(metadata.getStoredFilename());
        Path metadataFile = metadataPath.resolve(metadata.getId() + ".json");
        String exportPatternPrefix = metadata.getId() + "-";
        Path singleExportFile = exportsPath.resolve(metadata.getId() + ".json");

        try {
            Files.deleteIfExists(uploadFile);
            Files.deleteIfExists(metadataFile);
            Files.deleteIfExists(singleExportFile);
            try (Stream<Path> stream = Files.list(exportsPath)) {
                stream.filter(path -> path.getFileName().toString().startsWith(exportPatternPrefix))
                        .forEach(path -> {
                            try {
                                Files.deleteIfExists(path);
                            } catch (IOException ex) {
                                throw new IllegalStateException("删除导出文件失败: " + ex.getMessage(), ex);
                            }
                        });
            }
        } catch (IOException ex) {
            throw new IllegalStateException("删除文件失败: " + ex.getMessage(), ex);
        }
    }

    public void deleteAllData() {
        try {
            deleteDirectoryContents(uploadsPath);
            deleteDirectoryContents(metadataPath);
            deleteDirectoryContents(exportsPath);
        } catch (IOException ex) {
            throw new IllegalStateException("清除全部数据失败: " + ex.getMessage(), ex);
        }
    }

    private ExcelFileMetadata readMetadata(Path path) {
        try {
            return objectMapper.readValue(path.toFile(), ExcelFileMetadata.class);
        } catch (JacksonException ex) {
            throw new IllegalStateException("解析元数据失败: " + ex.getMessage(), ex);
        }
    }

    private String getExtension(String filename) {
        if (!StringUtils.hasText(filename) || !filename.contains(".")) {
            return ".xlsx";
        }
        return filename.substring(filename.lastIndexOf('.'));
    }

    private void initializeStorage() {
        try {
            Files.createDirectories(storageRoot);
            Files.createDirectories(uploadsPath);
            Files.createDirectories(metadataPath);
            Files.createDirectories(exportsPath);
        } catch (IOException ex) {
            throw new IllegalStateException("初始化存储目录失败: " + ex.getMessage(), ex);
        }
    }

    // 清空指定目录下一层内容，不递归保留目录本身，供整库清理时复用。
    private void deleteDirectoryContents(Path directory) throws IOException {
        if (Files.notExists(directory)) {
            return;
        }
        try (Stream<Path> stream = Files.list(directory)) {
            stream.forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ex) {
                    throw new IllegalStateException("删除目录内容失败: " + ex.getMessage(), ex);
                }
            });
        }
    }
}
