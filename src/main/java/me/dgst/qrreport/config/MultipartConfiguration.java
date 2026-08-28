package me.dgst.qrreport.config;

import jakarta.servlet.MultipartConfigElement;
import org.springframework.boot.web.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

@Configuration(proxyBeanMethods = false)
public class MultipartConfiguration {

    private static final long MAX_PDF_SIZE = 30L * 1024 * 1024;
    private static final long REQUEST_OVERHEAD = 1024L * 1024;

    @Bean
    MultipartConfigElement multipartConfigElement() {
        MultipartConfigFactory factory = new MultipartConfigFactory();
        factory.setMaxFileSize(DataSize.ofBytes(MAX_PDF_SIZE));
        factory.setMaxRequestSize(DataSize.ofBytes(MAX_PDF_SIZE + REQUEST_OVERHEAD));
        return factory.createMultipartConfig();
    }
}
