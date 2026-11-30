package com.proof.report.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.report.entity.Report;

// table: reports
public interface ReportRepository extends JpaRepository<Report, Long> {

}
