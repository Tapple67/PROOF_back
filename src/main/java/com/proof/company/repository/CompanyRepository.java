package com.proof.company.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.company.entity.Company;

// table: companies
public interface CompanyRepository extends JpaRepository<Company, Long> {

}
