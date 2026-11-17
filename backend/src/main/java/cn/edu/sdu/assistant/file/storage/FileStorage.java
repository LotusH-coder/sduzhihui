package cn.edu.sdu.assistant.file.storage;

import cn.edu.sdu.assistant.file.entity.FileAttachment;
import org.springframework.core.io.Resource;

/**
 * 对象存储适配器：屏蔽本地磁盘与云对象存储（OSS/COS/S3 等）的差异。
 * 新增存储后端时实现本接口并注册为 Spring Bean，文件服务按装配的实现读写。
 */
public interface FileStorage {

    /** 存储类型标识，写入 file_attachment.storage_type */
    String type();

    /** 写入文件内容，返回存储路径/存储键，写入 file_attachment.storage_path */
    String store(Long userId, String storedName, byte[] content);

    /** 读取已存储的文件内容 */
    Resource read(FileAttachment attachment);
}
