package com.proof.posting.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.posting.entity.Bookmark;

// table: bookmarks
public interface BookmarkRepository extends JpaRepository<Bookmark, Long> {

}
