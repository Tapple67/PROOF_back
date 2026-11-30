package com.proof.notification.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.notification.entity.PushToken;

// table: push_tokens
public interface PushTokenRepository extends JpaRepository<PushToken, Long> {

}
