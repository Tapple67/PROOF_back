package com.proof.document.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.document.entity.Chunk;

// table: chunks
public interface ChunkRepository extends JpaRepository<Chunk, Long> {

}
