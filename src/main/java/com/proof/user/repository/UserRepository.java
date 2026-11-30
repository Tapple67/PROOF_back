package com.proof.user.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.user.entity.User;

// table: users
public interface UserRepository extends JpaRepository<User, Long> {

}
