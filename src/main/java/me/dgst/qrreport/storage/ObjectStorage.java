package me.dgst.qrreport.storage;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;

public interface ObjectStorage {

    StoredObject put(String key, InputStream input, long size, String contentType);

    URI presignGet(String key, Duration ttl);

    void delete(String key);
}
