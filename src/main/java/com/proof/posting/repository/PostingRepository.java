package com.proof.posting.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.posting.entity.Posting;

// table: postings
public interface PostingRepository extends JpaRepository<Posting, Long> {

}
