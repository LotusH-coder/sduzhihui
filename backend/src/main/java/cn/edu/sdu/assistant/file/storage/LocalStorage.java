package cn.edu.sdu.assistant.file.storage;

import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.file.entity.FileAttachment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** 本地磁盘存储实现：按用户 ID 子目录隔离，根目录由 app.storage.local-path 配置 */
@Component
public class LocalStorage implements FileStorage {

    @Value("${app.storage.local-path}")
    private String root;

    @Override
    public String type() {
        return "LOCAL";
    }

    @Override
    public String store(Long userId, String storedName, byte[] content) {
        try {
            Path dir = Paths.get(root).toAbsolutePath().normalize().resolve(userId.toString());
            Files.createDirectories(dir);
            Path target = dir.resolve(storedName);
            Files.write(target, content);
            return target.toString();
        } catch (IOException e) {
            throw new BusinessException("文件保存失败");
        }
    }

    @Override
    public Resource read(FileAttachment attachment) {
        FileSystemResource resource = new FileSystemResource(attachment.getStoragePath());
        if (!resource.exists()) {
            throw new BusinessException("文件实体不存在");
        }
        return resource;
    }
}
