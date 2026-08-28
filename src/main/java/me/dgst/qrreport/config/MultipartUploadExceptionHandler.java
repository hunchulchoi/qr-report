package me.dgst.qrreport.config;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@ControllerAdvice
public class MultipartUploadExceptionHandler {

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<String> uploadedFileIsTooLarge() {
        return ResponseEntity.status(413)
                .contentType(MediaType.TEXT_HTML)
                .body("Uploaded file is too large. Maximum PDF size is 30 MiB.");
    }
}
