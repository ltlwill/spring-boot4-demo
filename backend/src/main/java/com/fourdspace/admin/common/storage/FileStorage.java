package com.fourdspace.admin.common.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

/**
 * 文件存储抽象：key 为库中保存的相对路径（yyyy/MM/uuid.ext）。
 *
 * @author 4dspace
 */
public interface FileStorage {

    void put(String key, InputStream in) throws IOException;

    Path path(String key);

    boolean exists(String key);

    boolean delete(String key);
}
