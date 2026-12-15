# 1. 빌드된 jar 파일을 가볍게 실행할 수 있는 JDK 21 경량화 가상 환경을 가져옵니다.
FROM alpine:3.20

# 2. Java 21 실행 환경 및 시간대 데이터 설치
RUN apk add --no-cache openjdk21-jre tzdata

# 3. 컨테이너 내부에서 작업할 기본 디렉토리를 생성하고 이동합니다.
WORKDIR /app
# 배포 이미지에서 운영 프로필을 활성화해 /app/.config의 설정을 읽습니다.
ENV SPRING_PROFILES_ACTIVE=prod

# 한국 시간대 설정 docker-compose에도 있지만 적용이 되지 않아 반영 추가
ENV TZ=Asia/Seoul

# 4. Gradle 빌드로 생성된 진짜 jar 파일 실물을 컨테이너 내부로 복사합니다.
# 💡 AlgoSync 프로젝트 빌드 시 생성되는 jar 파일 매칭
COPY build/libs/*-SNAPSHOT.jar app.jar

# 5. 컨테이너가 가동될 때 스프링 부트를 자동으로 실행하는 명령어입니다.
ENTRYPOINT ["java", "-jar", "app.jar"]
