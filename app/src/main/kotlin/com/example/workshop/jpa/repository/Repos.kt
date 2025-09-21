package com.example.workshop.jpa.repository


import com.example.workshop.jpa.model.*
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface UserIdentityRepo : JpaRepository<UserIdentity, Long>

@Repository
interface UserSequenceRepo : JpaRepository<UserSequence, Long>

@Repository
interface UserAssignedRepo : JpaRepository<UserAssigned, Long>