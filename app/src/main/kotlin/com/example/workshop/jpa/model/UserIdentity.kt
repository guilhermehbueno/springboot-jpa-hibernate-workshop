package com.example.workshop.jpa.model


import jakarta.persistence.*

@Entity @Table(name = "users_identity")
class UserIdentity(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0,
    @Column(nullable = false) var name: String = "",
    @Column(nullable = false) var email: String = ""
)