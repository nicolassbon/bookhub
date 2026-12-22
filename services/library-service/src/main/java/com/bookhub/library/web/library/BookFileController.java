package com.bookhub.library.web.library;

import com.bookhub.library.application.DeleteBookFileService;
import com.bookhub.library.application.GetBookFileService;
import com.bookhub.library.application.SaveReadingPositionService;
import com.bookhub.library.application.UploadBookFileService;
import com.bookhub.library.domain.BookFile;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/library")
@RequiredArgsConstructor
public class BookFileController {

  private final UploadBookFileService uploadBookFileService;
  private final GetBookFileService getBookFileService;
  private final DeleteBookFileService deleteBookFileService;
  private final SaveReadingPositionService saveReadingPositionService;

  @GetMapping("/me/files")
  public ResponseEntity<List<BookFileResponse>> getFiles(@AuthenticationPrincipal final Jwt jwt) {
    return ResponseEntity.ok(
        getBookFileService.forUser(userId(jwt)).stream().map(BookFileResponse::from).toList());
  }

  @PutMapping(path = "/books/{entryId}/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<BookFileResponse> uploadFile(
      @AuthenticationPrincipal final Jwt jwt,
      @PathVariable final UUID entryId,
      @RequestPart("file") final MultipartFile file) {
    final BookFile stored =
        uploadBookFileService.execute(
            userId(jwt),
            entryId,
            new UploadBookFileService.Upload(
                file.getOriginalFilename(), file.getSize(), file::getInputStream));
    return ResponseEntity.ok(BookFileResponse.from(stored));
  }

  @GetMapping("/books/{entryId}/file")
  public ResponseEntity<BookFileResponse> getFile(
      @AuthenticationPrincipal final Jwt jwt, @PathVariable final UUID entryId) {
    return ResponseEntity.ok(
        BookFileResponse.from(getBookFileService.forEntry(userId(jwt), entryId)));
  }

  @GetMapping("/books/{entryId}/file/content")
  public ResponseEntity<Resource> getFileContent(
      @AuthenticationPrincipal final Jwt jwt, @PathVariable final UUID entryId) {
    final GetBookFileService.Content content = getBookFileService.contentOf(userId(jwt), entryId);
    final BookFile file = content.file();
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(file.format().mediaType()))
        .cacheControl(CacheControl.noCache().cachePrivate())
        .eTag(file.storageKey().toString())
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(new FileSystemResource(content.path()));
  }

  @DeleteMapping("/books/{entryId}/file")
  public ResponseEntity<Void> deleteFile(
      @AuthenticationPrincipal final Jwt jwt, @PathVariable final UUID entryId) {
    deleteBookFileService.execute(userId(jwt), entryId);
    return ResponseEntity.noContent().build();
  }

  @PutMapping("/books/{entryId}/file/position")
  public ResponseEntity<Void> savePosition(
      @AuthenticationPrincipal final Jwt jwt,
      @PathVariable final UUID entryId,
      @Valid @RequestBody final SaveReadingPositionRequest request) {
    saveReadingPositionService.execute(
        userId(jwt), entryId, request.location(), request.fraction());
    return ResponseEntity.noContent().build();
  }

  private UUID userId(final Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
