package com.example.workshop.jpa.model

import jakarta.persistence.*

@Entity @Table(name = "users_sequence")
@SequenceGenerator(name = "user_seq_seq", sequenceName = "user_seq_seq", allocationSize = 50)
class UserSequence(
    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "user_seq_seq")
    var id: Long = 0,
    @Column(nullable = false) var name: String = "",
    @Column(nullable = false) var email: String = "",
)