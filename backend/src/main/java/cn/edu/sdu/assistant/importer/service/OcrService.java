package cn.edu.sdu.assistant.importer.service;
import cn.edu.sdu.assistant.common.exception.BusinessException; import org.springframework.beans.factory.annotation.Value; import org.springframework.stereotype.Service; import java.nio.charset.StandardCharsets; import java.nio.file.*; import java.util.*;
@Service
public class OcrService {
 private final String command; private final String language;
 public OcrService(@Value("${app.ocr.command:}")String command,@Value("${app.ocr.language:chi_sim+eng}")String language){this.command=command;this.language=language;}
 public boolean configured(){return !command.isBlank()&&Files.isRegularFile(Path.of(command));}
 public Map<String,Object> capability(){return Map.of("configured",configured(),"provider","TESSERACT_LOCAL","language",language,"message",configured()?"本地图片识别可用":"图片可上传；配置 TESSERACT_COMMAND 后启用本地内容识别");}
 public String recognize(Path image){if(!configured())throw new BusinessException("本地 OCR 尚未配置");try{Process p=new ProcessBuilder(command,image.toString(),"stdout","-l",language,"--psm","6").redirectErrorStream(true).start();String out=new String(p.getInputStream().readAllBytes(),StandardCharsets.UTF_8);if(p.waitFor()!=0)throw new BusinessException("图片识别失败："+out);return out.trim();}catch(BusinessException e){throw e;}catch(Exception e){Thread.currentThread().interrupt();throw new BusinessException("图片识别服务调用失败");}}
}

