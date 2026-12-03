package com.proof.application.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.application.entity.Application;

// table: applications
public interface ApplicationRepository extends JpaRepository<Application, Long> {

}
