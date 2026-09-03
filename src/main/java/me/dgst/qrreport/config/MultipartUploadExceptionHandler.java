package me.dgst.qrreport.config;

import java.nio.charset.StandardCharsets;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@ControllerAdvice
public class MultipartUploadExceptionHandler {

    private static final MediaType HTML_UTF8 = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<String> uploadedFileIsTooLarge() {
        return ResponseEntity.status(413)
                .contentType(HTML_UTF8)
                .body("올린 파일이 너무 큽니다. PDF는 30MB 이하만 올릴 수 있습니다.");
    }
}
