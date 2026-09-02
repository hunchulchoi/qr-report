package me.dgst.qrreport.search;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.lucene.store.FSDirectory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(ReportSearchProperties.class)
class ReportSearchConfiguration {

    @Bean(destroyMethod = "close")
    ReportLuceneIndex reportLuceneIndex(ReportSearchProperties properties) throws IOException {
        if (":memory:".equals(properties.indexDirectory())) {
            return ReportLuceneIndex.inMemory();
        }
        Path path = Path.of(properties.indexDirectory()).toAbsolutePath();
        Files.createDirectories(path);
        return new ReportLuceneIndex(FSDirectory.open(path));
    }
}
