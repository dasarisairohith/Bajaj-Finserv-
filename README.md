# Quiz Leaderboard System - Internship Assignment

Java implementation for Bajaj Finserv Health SRM quiz task.

## Candidate Details

- Register Number: `RA2311003011219`

## Problem Statement

The system returns quiz events across 10 polls (`poll=0..9`).  
Some events can repeat in later polls.  
We must deduplicate by `(roundId + participant)`, compute final participant totals, generate the leaderboard, and submit once.

## Approach

1. Call `GET /quiz/messages` for poll values `0` to `9`.
2. Wait `5 seconds` between each poll.
3. Collect all events from all 10 responses.
4. Deduplicate events using key: `roundId + participant`.
5. Aggregate score per participant.
6. Sort leaderboard by `totalScore` (descending).
7. Compute total score across all participants.
8. Submit one time using `POST /quiz/submit`.

## Tech Stack

- Java 17
- Maven
- Gson (`com.google.code.gson:gson`)
- Java `HttpClient` (built-in)

## Project Structure

- `pom.xml` - Maven build config
- `src/main/java/Main.java` - Complete assignment logic

## API Endpoints

- `GET https://devapigw.vidalhealthtpa.com/srm-quiz-task/quiz/messages?regNo=<REG_NO>&poll=<0-9>`
- `POST https://devapigw.vidalhealthtpa.com/srm-quiz-task/quiz/submit`

## How to Run

### 1) Prerequisites

- Install Java 17
- Install Maven
- Ensure `java` and `mvn` are available in PATH

### 2) Compile + Dry Run (No Submission)

```bash
mvn -q compile exec:java -Dexec.args="--no-submit"
```

### 3) Final Submission Run (Submit Once)

```bash
mvn -q compile exec:java
```

### 4) Optional Custom Register Number

```bash
mvn -q compile exec:java -Dexec.args="--reg-no=YOUR_REG_NO --no-submit"
```

## Output

The program prints:
- Poll progress and events fetched
- Final sorted leaderboard
- Combined total score
- Submission response (`isCorrect`, `isIdempotent`, `submittedTotal`, `expectedTotal`, `message`)

## Duplicate Handling Logic

For every event:
- Build key as `roundId + "|" + participant`
- If key already processed -> ignore
- Else add score to that participant

This ensures duplicate API data does not inflate totals.

## Assignment Checklist Mapping

- 10 polls executed: Yes (`0..9`)
- 5-second interval maintained: Yes
- Duplicate handling: Yes (`roundId + participant`)
- Correct leaderboard generation: Yes
- Total score computation: Yes
- Submit once: Yes (default run)

## Repository Link Format (for form)

Use this format while submitting:

`https://github.com/your-username/your-repo.git`
