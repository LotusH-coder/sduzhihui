package cn.edu.sdu.assistant.importer.dto;
import cn.edu.sdu.assistant.importer.entity.*; import java.util.List; import java.util.Map;
public record ImportBatchView(DataImportBatch batch, List<DataImportCandidate> candidates, Map<String,Object> capability) {}

