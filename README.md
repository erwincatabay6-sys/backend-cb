# Cellbank Repair Management System · Backend

Cellbank is a full-stack capstone project for managing cellphone and laptop repairs. This repository contains the Java and Spring Boot REST API behind the staff workspace and public tracking page. It stores repair history, technician assignments, status updates, and payments in PostgreSQL.

The API checks a technician’s assignment before allowing access to a repair. Customers use a tracking code to view progress updates, while internal notes stay in the staff workspace. The service also sends account verification emails and repair notifications.

## AI troubleshooting assistant

Technicians can ask for a second opinion while inspecting a device. The Spring Boot service combines the reported problem with recorded findings, parts already used, and previous repairs for the same device. Technicians can also attach inspection photos. The backend sends this context to the OpenAI Responses API for suggestions on what to check next. The technician verifies the diagnosis and decides how to proceed.

## Tech stack

| Area | Technology |
| --- | --- |
| Language and build | Java 17, Maven |
| HTTP API and input validation | Spring Boot, Spring MVC, Jakarta Validation |
| Authentication and authorization | Spring Security, server-side sessions |
| Persistence | Spring Data JPA, PostgreSQL |
| Email | Spring Mail over SMTP |

[Frontend repository and screenshots](https://github.com/erwincatabay6-sys/CellBank#screenshots)
