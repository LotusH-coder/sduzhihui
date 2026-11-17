package cn.edu.sdu.assistant.file.service;
import cn.edu.sdu.assistant.common.exception.BusinessException; import cn.edu.sdu.assistant.common.security.UserContext; import cn.edu.sdu.assistant.file.entity.FileAttachment; import cn.edu.sdu.assistant.file.mapper.FileAttachmentMapper; import cn.edu.sdu.assistant.file.storage.FileStorage; import com.baomidou.mybatisplus.core.toolkit.Wrappers; import lombok.RequiredArgsConstructor; import org.springframework.core.io.Resource; import org.springframework.stereotype.Service; import org.springframework.web.multipart.MultipartFile; import java.nio.charset.StandardCharsets; import java.nio.file.Path; import java.security.MessageDigest; import java.security.NoSuchAlgorithmException; import java.util.HexFormat; import java.util.UUID;
@Service @RequiredArgsConstructor
public class LocalFileService {
    private final FileAttachmentMapper mapper; private final FileStorage storage;
    public FileAttachment save(MultipartFile file,String businessType,Long businessId){ if(file.isEmpty())throw new BusinessException("文件不能为空"); Long userId=UserContext.requireUserId(); byte[] content; String original=Path.of(file.getOriginalFilename()==null?"file":file.getOriginalFilename()).getFileName().toString(); try{content=file.getInputStream().readAllBytes();}catch(Exception e){throw new BusinessException("文件保存失败");} return saveContent(userId,original,content,file.getContentType(),businessType,businessId); }
    public FileAttachment saveText(String fileName,String content,String businessType,Long businessId){ Long userId=UserContext.requireUserId(); String safe=fileName.replaceAll("[^A-Za-z0-9._-]","_"); return saveContent(userId,safe,content.getBytes(StandardCharsets.UTF_8),"text/markdown",businessType,businessId); }
    /** 统一落库入口：先按内容哈希做同用户去重，命中则复用已有附件记录，不重复落盘 */
    private FileAttachment saveContent(Long userId,String original,byte[] content,String mimeType,String businessType,Long businessId){
        String hash=sha256(content);
        FileAttachment duplicate=mapper.selectOne(Wrappers.<FileAttachment>lambdaQuery()
                .eq(FileAttachment::getUserId,userId)
                .eq(FileAttachment::getContentHash,hash)
                .last("LIMIT 1"));
        if(duplicate!=null) return duplicate;
        String stored=UUID.randomUUID()+"_"+original;
        String path=storage.store(userId,stored,content);
        FileAttachment a=new FileAttachment();
        a.setUserId(userId); a.setOriginalName(original); a.setStoredName(stored);
        a.setStorageType(storage.type()); a.setStoragePath(path); a.setContentHash(hash);
        a.setMimeType(mimeType); a.setFileSize((long)content.length);
        a.setBusinessType(businessType); a.setBusinessId(businessId);
        mapper.insert(a); return a;
    }
    public FileAttachment requireOwned(Long id){FileAttachment a=mapper.selectById(id);if(a==null||!UserContext.requireUserId().equals(a.getUserId()))throw new BusinessException("文件不存在或无权访问");return a;}
    /** 访问鉴权：属主本人可见；学院审核账号可下载学生的综测证明材料（业务类型 ASSESSMENT），用于审核核对 */
    public FileAttachment requireAccessible(Long id){FileAttachment a=mapper.selectById(id);if(a==null)throw new BusinessException("文件不存在或无权访问");if(UserContext.requireUserId().equals(a.getUserId()))return a;if("REVIEWER".equals(UserContext.requireRole())&&"ASSESSMENT".equals(a.getBusinessType()))return a;throw new BusinessException("文件不存在或无权访问");}
    public java.util.Map<Long,FileAttachment> ownedByIds(java.util.Collection<Long> ids){ if(ids==null||ids.isEmpty())return java.util.Map.of(); Long userId=UserContext.requireUserId(); return mapper.selectBatchIds(ids).stream().filter(a->userId.equals(a.getUserId())).collect(java.util.stream.Collectors.toMap(FileAttachment::getId,a->a)); }
    public Resource resource(FileAttachment attachment){ return storage.read(attachment); }
    /** 文件内容 SHA-256（小写十六进制） */
    private String sha256(byte[] content){ try{ return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content)); }catch(NoSuchAlgorithmException e){ throw new BusinessException("文件哈希计算失败"); } }
}
