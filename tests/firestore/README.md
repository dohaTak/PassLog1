# Firestore 권한 확인

이 테스트는 실제 팀 데이터 대신 `demo-passlog` Firestore Emulator에서 실행합니다. Android 앱에는 테스트용 라이브러리를 추가하지 않습니다.

Node.js와 Firebase CLI, `firebase`, `@firebase/rules-unit-testing`을 별도 테스트 환경에 설치하고 Firestore Emulator를 `127.0.0.1:18080`에서 실행합니다. 그 환경에서 `node check-rules.mjs`를 실행합니다. 테스트는 저장소의 `firestore.rules`를 읽습니다.

2026-11-08 기준 86개 검사를 통과했습니다. 방장 생성, 비멤버 코드 참여, 내부 조회 차단, 담당자 완료 변경, 일정 취소, 자료 등록자 수정·삭제와 잘못된 입력을 확인합니다. 시간 후보·본인 응답·확정 후 잠금·일정과 확정의 일괄 저장·방장 출석 기록 권한도 포함합니다. 실제 앱 두 계정의 화면 조작 검증은 별도로 진행합니다.

스터디 삭제·복구 시 권한, 삭제 중 새 참여·내부 자료 접근 차단, 복구 후 기존 기록 접근을 포함합니다.
