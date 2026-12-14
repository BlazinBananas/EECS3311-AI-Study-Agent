# AI Study and Learning Agent (StudyAgent Workbench)

![Status](https://img.shields.io/badge/Status-Stage_3_Complete-brightgreen?style=flat)
![Java](https://img.shields.io/badge/Java-25-ED8B00?style=flat&logo=openjdk&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-Build-C71A36?style=flat&logo=apachemaven&logoColor=white)
![Tests](https://img.shields.io/badge/JUnit_5-14_Passing-brightgreen?style=flat)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=flat&logo=docker&logoColor=white)
![OpenAI](https://img.shields.io/badge/OpenAI-412991?style=flat&logo=openai&logoColor=white)

**Course:** EECS 3311 - Software Design  
**Institution:** York University  
**Author:** Ihsan Hussain

---

## About This Project

This repository contains the design, implementation, testing, and validation of **StudyAgent Workbench**, an AI-powered study and learning agent built in Java. The system ingests local course materials (`.pdf`, `.txt`, `.md`), generates interactive flashcards and adaptive quizzes, creates and grades Java coding problems, manages guided Pomodoro study sessions and cumulative timed exams, and provides subject-grounded natural language tutoring.

At runtime, the agent supports toggling between local self-hosted LLMs (**LM Studio** or **Ollama** for offline privacy and local GPU acceleration) and cloud APIs (**OpenAI**). For Stage 3 validation, it also includes a headless, strictly offline `--eval-session` harness instrumented with OpenTelemetry for reproducible multi-turn evaluation inside Docker with KUMA.

## Project Navigation

- [Stage 1: Software and Agent Design](Stage1_Report.md)
- [Stage 2: Implementation & Verification Report](Stage2_Report.md)
- [Stage 3: Testing, Validation & KUMA Evaluation Report](Stage3_Report.md)
- **UML & Sequence Diagrams:** [`Diagrams/`](Diagrams/)
- **Sample Course Materials (F02):** [`sample-course-notes/`](sample-course-notes/)

---

## Tech Stack & Architecture

- **Language & Build:** Java 25, Apache Maven (`pom.xml`), runnable shaded JAR via `maven-shade-plugin` (`target/study-agent-1.0.0.jar`)
- **Execution Modes (`AppLauncher`):**
  - **Desktop GUI (default):** Modernized Java Swing with **FlatLaf 3.7.2** (Dark/Light Mode, custom `Graphics2D` charts, and full-screen focus modals)
  - **Interactive CLI (`--cli`):** Terminal menu using `Scanner`
  - **Headless Evaluation (`--eval-session`):** Persistent UTF-8 JSON-lines multi-turn session (`EvalMain`) with OpenTelemetry OTLP trace export (`EvalTrace`, `EvalTelemetry`) and offline course-note preloading
- **AI Integration:** Local HTTP/1.1 clients for **LM Studio** (`:1234/v1/chat/completions`, evaluated with `mistralai/ministral-3-14b-reasoning` and tested with `Qwen3-8B`) and **Ollama** (`:11434/api/generate`, `llama3.1:8b`), plus Cloud HTTPS client for **OpenAI API** (`gpt-4o-mini`). Supports system-prompt guardrails and environment-variable configuration overrides (`LLM_PROVIDER`, `OPENAI_BASE_URL`, `OPENAI_API_KEY`, `OPENAI_MODEL`).
- **RAG & Document Processing:** Apache PDFBox `2.0.30` (local PDF text extraction), Google Gson `2.10.1` (LLM JSON parsing and workspace persistence), paragraph-preserving chunking, and case-insensitive token retrieval with stop-word filtering and IDF scoring (`DocumentManager`). Live web search (`WebSearchTool`) is disabled in offline evaluation mode.
- **Verification & Contracts:** JUnit 5 (`junit-jupiter:5.14.2`) with 14 deterministic offline tests, Design by Contract (DbC), Java Modeling Language (JML) specifications, and containerized KUMA (`CAND-016` Tutoring) evaluation on `eclipse-temurin:25-jre`.
- **Implemented GoF Design Patterns:**
  1. **Facade Pattern (`StudyAgentFacade`):** Unified interface decoupling `MainGUI`, `CLI`, and `EvalMain` from the RAG, LLM, Factory, Session, and Analytics subsystems.
  2. **Strategy Pattern (`LLMStrategy`, `LocalOllamaClient`, `CloudOpenAIClient`):** Interchangeable local and cloud AI inference algorithms with system-prompt support.
  3. **Factory Method Pattern (`StudyMaterialFactory`, `FlashcardFactory`, `QuizFactory`):** Validated JSON parsing and instantiation of `Flashcard` and `Quiz` domain objects.
  4. **Command Pattern (`Command`, `SubmitAnswerCommand`, `SessionManager`, `StudySession`):** Reversible quiz answer submissions supporting multi-step `undo()` via a pre-execution state history stack.
  5. **Observer Pattern (`ProgressObserver`, `AnalyticsDashboard`, `SessionManager`):** Real-time publish-subscribe updates to the analytics dashboard and visual mastery bar chart upon session completion.

---

## Stage 3 Evaluation & Verification Highlights

- **Deterministic Offline Unit & Regression Suite (`mvn test`):** 14/14 passing tests across `EvalSessionRegressionTest` (4), `FactoryAndRagTest` (4), and `SessionAndContractTest` (6), verifying bundled note loading, full-sentence Observer/DbC retrieval without truncation, offline evaluation without web fallback, JSON-lines formatting, and multi-turn state persistence.
- **KUMA Behavioral Evaluation (`CAND-016` Tutoring, `eclipse-temurin:25-jre` + local LM Studio):**

| Metric                         |   Baseline (10 Cases)    | Post-Fix (2 Retests) |
| :----------------------------- | :----------------------: | :------------------: |
| **Case Pass Rate**             |       0 / 10 (0%)        |   **1 / 2 (50%)**    |
| **Step Pass Rate**             |       3 / 30 (10%)       |   **4 / 6 (67%)**    |
| **Average Issues per Case**    |      2.8 (28 total)      |  **1.0 (2 total)**   |
| **Turns Reaching LLM**         |       7 / 30 (23%)       |   **6 / 6 (100%)**   |
| **False Local-Notes Refusals** | Frequent (Cases 1 to 10) |        **0**         |

Full root-cause traces, Codex development iterations, and retest details are documented in [Stage3_Report.md](Stage3_Report.md).

---

## Prerequisites & Local Setup

1. **JDK & Maven:** Install **Java 25** (configured in `pom.xml`) and **Apache Maven 3.9+**.
2. **Clone the Repository:**
   ```bash
   git clone [https://github.com/blazinbananas/EECS3311-AI-Study-Agent.git](https://github.com/blazinbananas/EECS3311-AI-Study-Agent.git)
   cd EECS3311-AI-Study-Agent
   ```
3. **Configure Local LLM or API Settings:**
   - For local inference, start **LM Studio** on port `1234` (OpenAI-compatible server) or **Ollama** on port `11434`.
   - Pass credentials via environment variables (`LLM_PROVIDER`, `OPENAI_BASE_URL`, `OPENAI_API_KEY`, `OPENAI_MODEL`) or place local settings in `config.local.json` (ignored by `.gitignore` so secrets are never committed).
4. **Run Deterministic Tests & Package the JAR:**
   ```bash
   mvn test
   mvn package
   ```
5. **Run the Application:**

   ```bash
   # Launch Desktop GUI
   java -jar target/study-agent-1.0.0.jar

   # Launch Interactive CLI
   java -jar target/study-agent-1.0.0.jar --cli

   # Launch Headless Evaluation Session (JSON-lines stdin/stdout)
   java -jar target/study-agent-1.0.0.jar --eval-session
   ```
