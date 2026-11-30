# Cellbank Repair Management System · Backend

Cellbank is a full-stack capstone project for managing cellphone and laptop repairs. This repository contains the Java and Spring Boot REST API behind the staff workspace and public tracking page. It stores repair history, technician assignments, status updates, and payments in PostgreSQL.

The API checks a technician’s assignment before allowing access to a repair. Customers use a tracking code to view progress updates, while internal notes stay in the staff workspace. The service also sends account verification emails and repair notifications.

## Tech stack

| Area | Technology |
| --- | --- |
| Language and build | Java 17, Maven |
| HTTP API and input validation | Spring Boot, Spring MVC, Jakarta Validation |
| Authentication and authorization | Spring Security, server-side sessions |
| Persistence | Spring Data JPA, PostgreSQL |
| Email | Spring Mail over SMTP |

[Frontend repository and screenshots](https://github.com/erwincatabay6-sys/CellBank#screenshots)
