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

## Screenshot

The frontend’s **Financial Records** view shows how the shop uses payment data. Staff can compare the agreed repair price with payments received, see the balance for each repair, and filter for partially paid jobs. The screenshot uses sample records from the frontend browser tests.

![Financial Records showing monthly payments and two partially paid sample repairs](https://raw.githubusercontent.com/erwincatabay6-sys/CellBank/0f4e0204068178c269c93ea51b5ab2fa2696956d/tests/browser/reports-review/reports-financial-1440.png)

[Frontend repository and additional screenshots](https://github.com/erwincatabay6-sys/CellBank)
