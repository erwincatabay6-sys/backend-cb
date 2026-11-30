# Cellbank Repair Management System · Backend

This Java API powers Cellbank, a cellphone and laptop repair management system for Zeeshan Cellphone Accessories in Alaminos City. It stores each repair’s device, technician assignment, status history, and payments so staff can follow the job from intake to release.

The API enforces staff roles and technician assignments. Customers can look up progress with a tracking code and see customer-facing updates. Email supports staff account verification and repair notifications.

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
