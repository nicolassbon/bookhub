package com.bookhub.library.infrastructure.persistence;

import com.bookhub.library.domain.BookFile;
import com.bookhub.library.domain.ReadingPosition;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface BookFileEntityMapper {

  @Mapping(target = "position", source = "entity")
  BookFile toDomain(BookFileEntity entity);

  @Mapping(target = "readingLocation", source = "position.location")
  @Mapping(target = "readingFraction", source = "position.fraction")
  @Mapping(target = "positionUpdatedAt", source = "position.updatedAt")
  BookFileEntity toEntity(BookFile domain);

  default ReadingPosition toPosition(final BookFileEntity entity) {
    if (entity.getReadingLocation() == null) {
      return null;
    }
    return new ReadingPosition(
        entity.getReadingLocation(), entity.getReadingFraction(), entity.getPositionUpdatedAt());
  }
}
