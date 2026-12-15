# AlgoSync 작업 가이드

AlgoSync(알봇) 백엔드는 프로그래머스 풀이를 Chrome 확장 프로그램에서 받아 저장하고, Gemini와 NVIDIA API를 통해 알고리즘 코드 리뷰를 제공합니다.

## 프로젝트 구조

- `src/main/java/com/algosync/backend/AlgosyncApplication.java`는 Spring Boot 진입점이며 `@EnableAsync`로 비동기 처리를 활성화합니다.
- `domain/submission`은 제출 API와 저장 흐름을 담당합니다. `SubmissionController`에서 동기 저장(`/api/submission/save`), 비동기 저장(`/api/submission/save-async`), 리뷰 조회(`/api/submission/review`)의 호출 흐름을 확인할 수 있습니다.
- `domain/review`에는 리뷰 처리, 비동기 작업, 프롬프트, 외부 AI 연동 코드가 있습니다. `domain/problem`과 `domain/users`는 문제와 사용자 정보를 관리합니다.
- PostgreSQL 데이터 접근은 MyBatis에서 Spring Data JPA로 전환했습니다. 데이터 접근 코드를 변경할 때는 도메인별 `*JpaRepository`와 Entity를 먼저 확인합니다.
- 전환 이전의 MyBatis Mapper 인터페이스와 `src/main/resources/mapper`의 XML 파일이 남아 있을 수 있습니다. 해당 파일을 수정하거나 제거하기 전에 실제 호출 여부를 확인합니다.
- `src/main/resources/application.properties`의 기본 프로필은 `local`입니다. 환경별 설정은 `application-local.properties`와 `application-prod.properties`에서 확인합니다.

## 빌드와 검증

`build.gradle`은 Java 21과 Spring Boot 4.0.6을 사용합니다. 의존성과 버전은 `build.gradle`을 기준으로 확인합니다. 로컬에서 Gradle이 JDK 21을 찾지 못하면 IntelliJ의 Gradle JVM 또는 터미널의 `JAVA_HOME`을 JDK 21 설치 경로로 설정합니다.

```powershell
.\gradlew.bat test
.\gradlew.bat bootRun
```

첫 번째 명령은 테스트를 실행하고 두 번째 명령은 로컬에서 서버를 시작합니다. `AlgosyncApplicationTests`는 Spring 컨텍스트를 로딩하므로 실패 시 로컬 데이터베이스와 설정값을 확인합니다. 환경 문제로 검증이 막히면 실행한 명령과 실패 원인을 작업 결과에 남깁니다.

### GitHub Actions CI

- [Backend CI](.github/workflows/ci.yml)는 브랜치 푸시와 PR 생성·업데이트 시 Ubuntu에서 Java 21로 `bash ./gradlew check --continue`를 실행합니다. Gradle의 `check`에는 테스트와 Checkstyle 검사가 포함됩니다. Windows에서 같은 검사를 실행하려면 로컬 설정을 준비한 뒤 `.\gradlew.bat check --continue`를 사용합니다.
- CI는 `ci` 프로필, 임시 PostgreSQL 16 서비스, Gemini·NVIDIA 테스트용 환경 변수를 사용합니다.
- Checkstyle 규칙은 [checkstyle.xml](config/checkstyle/checkstyle.xml)에서 관리합니다. 실행 결과는 GitHub의 **Actions** 또는 PR의 **Checks** 탭에서 확인합니다. 테스트와 Checkstyle 리포트는 해당 실행의 `verification-reports` 아티팩트에서 다운로드할 수 있습니다.

## 변경 원칙

- 수정할 도메인의 기존 서비스, DTO, Repository 패턴을 따르고 사용자가 작업 중인 변경을 보존합니다.
- 확장 프로그램과 연동하는 API의 URL, 요청·응답 필드, 비동기 리뷰 상태의 호환성을 유지합니다. 계약 변경이 요청되면 영향받는 호출과 DTO를 함께 확인합니다.
- 리뷰 처리 변경 시 Gemini에서 NVIDIA로 전환하는 조건과 비동기 작업의 성공·실패 상태 기록을 확인합니다.
- API 키와 데이터베이스 자격 증명은 외부 설정으로 주입하고 문서, 코드, 로그에 실제 값을 남기지 않습니다.
