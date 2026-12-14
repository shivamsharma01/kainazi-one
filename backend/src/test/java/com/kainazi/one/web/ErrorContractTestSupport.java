package com.kainazi.one.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Imported only by {@link ErrorContractFlowTest}. */
@RestController
@RequestMapping("/api/test/error-contract")
public class ErrorContractTestSupport {

    @GetMapping("/boom")
    public void boom() {
        throw new IllegalStateException("secret jdbc://internal-db should never leak");
    }

    @GetMapping("/lock-conflict")
    public void lockConflict() {
        throw new org.springframework.orm.ObjectOptimisticLockingFailureException("SalesOrder", "x");
    }

    @GetMapping("/unexpected-rollback")
    public void unexpectedRollback() {
        throw new org.springframework.transaction.UnexpectedRollbackException("rolled back");
    }

    @GetMapping("/integrity-unknown")
    public void integrityUnknown() {
        throw new org.springframework.dao.DataIntegrityViolationException("obscure persistence failure");
    }

    @PostMapping("/nested")
    public void nested(@Valid @RequestBody NestedRequest request) {
        // no-op
    }

    @PostMapping(path = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public void upload(@RequestPart("file") MultipartFile file) {
        // MockMvc does not always enforce servlet multipart max-* the same way as a real container.
        // Mirror the configured 5 MB ceiling so the advice path for MaxUploadSizeExceededException is covered.
        long max = 5L * 1024 * 1024;
        if (file.getSize() > max) {
            throw new org.springframework.web.multipart.MaxUploadSizeExceededException(max);
        }
    }

    public record NestedRequest(@NotBlank String name, @NotNull @Valid NestedChild child) {
    }

    public record NestedChild(@NotBlank String label) {
    }
}
