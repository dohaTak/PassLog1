# PassLog Android

스터디 그룹 앱의 중간발표용 안드로이드 구현 프로젝트입니다. Kotlin, Firebase Authentication, Cloud Firestore를 사용합니다. 현재 구현 화면은 로그인, 스터디 생성·참여, 앱 전체 메인, 개별 스터디 홈, 주차 목표, 할 일, 일정, 자료 링크입니다.

## Android Studio에서 열기

1. Android Studio에서 **Open**을 누르고 `PassLogAndroid` 폴더를 선택합니다.
2. Gradle 동기화가 끝날 때까지 기다립니다. 설치된 Android SDK 36이 필요합니다.
3. 이 폴더에는 팀 전용 Firebase 연결 파일이 이미 들어 있습니다. Gradle 동기화 후 앱을 실행할 수 있습니다.

## Firebase 연결

1. [PassLog-404 Firebase 프로젝트](https://console.firebase.google.com/project/paog-404/overview)에 Android 앱 `com.team404.passlog`를 등록했습니다.
2. `app/google-services.json`에 팀 프로젝트의 앱 설정을 넣었습니다.
3. Firebase Authentication의 이메일·비밀번호 로그인과 서울 리전의 Cloud Firestore를 켰습니다.
4. `firestore.rules`의 구성원별 접근 규칙을 Firestore에 게시했습니다.
5. 앱을 실행한 뒤 아래 순서로 확인합니다.

`app/google-services.json`은 이 컴퓨터의 프로젝트 폴더에 있지만 `.gitignore`에 포함되어 Git에는 올라가지 않습니다. 팀원에게 프로젝트를 전달할 때는 이 파일도 함께 전달해야 합니다. 다른 Firebase 프로젝트에 연결하려면 Firebase 콘솔에서 해당 프로젝트용 파일을 받아 교체합니다.

## 연결 확인 결과

- Firebase 설정을 포함한 `assembleDebug` 빌드 성공.
- 임시 계정의 Firebase 회원가입과 로그인 성공. 검사 후 임시 계정 삭제.
- 로그인한 사용자의 빈 스터디 목록 조회 성공(HTTP 200), 다른 사용자 문서 조회 차단(HTTP 403).
- 이 컴퓨터의 Android 에뮬레이터가 시작되지 않아 앱 화면에서 스터디 생성·코드 참여 흐름은 아직 실행하지 못했습니다. 실제 휴대폰 또는 정상 실행되는 에뮬레이터에서 아래 두 계정 흐름을 확인해야 합니다.

## 두 계정으로 확인할 흐름

1. 계정 A로 회원가입하고 스터디를 만듭니다. 표시된 초대 코드를 복사합니다.
2. 주차 목표와 할 일을 등록합니다. 담당자를 계정 B로 지정하려면 B가 먼저 코드로 참여해야 합니다.
3. 계정 B로 가입·로그인한 뒤 코드를 입력합니다. 스터디 이름을 확인하고 참여합니다.
4. 계정 A가 B에게 할 일을 배정합니다. 계정 B의 앱 전체 메인에 할 일이 표시되는지 확인합니다.
5. B가 자신의 할 일을 완료합니다. 주차의 `할 일 완료율`이 바뀌는지 확인합니다.
6. A가 모임 일정과 자료 링크를 등록합니다. B에게 해당 스터디 정보가 보이는지 확인합니다.
7. 별도 스터디를 하나 더 만들고, 앱 전체 메인에 두 스터디의 준비사항이 함께 표시되는지 확인합니다.

## 저장 구조

```text
users/{uid}
  memberships/{studyId}
studies/{studyId}
  members/{uid}
  weeks/{weekId}
  tasks/{taskId}
  meetings/{meetingId}
  materials/{materialId}
```

스터디의 자동 문서 ID를 초대 코드로 사용합니다. 따라서 별도의 코드 생성 버튼은 없습니다. 자료는 파일 업로드 없이 제목과 HTTPS 공유 링크만 저장합니다. 완료율은 해당 주차의 완료한 할 일 수를 전체 할 일 수로 나눠 화면에서 계산합니다.

## 현재 범위

의견·투표, 가능 시간 비교, 출석, 알림, 파일 직접 업로드는 중간발표 구현 범위에 포함하지 않았습니다. 일정 취소, 자료 삭제, 오프라인 동기화와 정교한 입력 UI도 후속 작업입니다.
