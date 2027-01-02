# 공동구매 API 명세 초안

상태: 검토 초안. [도메인 명세](group-buy-domain.md)의 확정 규칙을 반영했다. 백엔드는 Java·Spring이며 포인트 전액, Toss 전액, 혼합 결제를 지원한다. 가입 포인트는 기본 3,000점이고 설정값으로 변경할 수 있다. 구매 적립률은 Toss 실제 결제액의 1%다. 첫 관리자 권한은 사용자가 DB에서 설정한다.

## 회원·운영자 자격 API

| 메서드·경로 | 목적 | 주요 규칙 |
| --- | --- | --- |
| `GET /auth/me` | 현재 세션 역할 조회 | 세션의 `MEMBER`·`OPERATOR`·`ADMIN` 역할만 반환; 비로그인 `401`; 업무 데이터 조회와 분리 |
| `GET /auth/csrf` | CSRF 토큰 조회 | 세션 쿠키와 함께 토큰을 받아 변경 요청의 `X-CSRF-TOKEN` 헤더에 전송 |
| `POST /auth/signup` | 이메일·비밀번호 가입 | 이메일 중복 방지; 가입 포인트 3,000점 1회 지급; 가입만으로 로그인하지 않음 |
| `POST /auth/login` | 기본 로그인 | 인증 성공 시 서버 세션과 `HttpOnly` 쿠키로 로그인 상태 생성 |
| `POST /auth/demo-login` | 공개 체험 로그인 | `account`가 `OPERATOR`면 회원 ID 1, `MEMBER`면 회원 ID 2로 세션 생성; 지정 역할 확인 |
| `POST /auth/logout` | 로그아웃 | 현재 세션 종료; 이후 CSRF 토큰 재조회 필요 |
| `GET /me/addresses` | 내 배송지 목록 조회 | 본인 배송지만 반환 |
| `POST /me/addresses` | 배송지 등록 | 수령인·연락처·우편번호·주소 입력; 기본 배송지 지정 가능 |
| `PATCH /me/addresses/{addressId}` | 배송지 수정·기본 배송지 변경 | 본인 배송지만 변경 |
| `DELETE /me/addresses/{addressId}` | 배송지 삭제 | 본인 배송지만 삭제; 기존 주문의 주소 사본은 유지 |
| `POST /operator-applications` | 운영자 자격 신청 | 로그인 회원만 신청; 반려 후 즉시 재신청 가능; 대기·승인 중복 신청 방지 |
| `GET /operator-applications/me` | 최근 내 신청 상태 조회 | 본인의 가장 최근 신청만 조회 |
| `GET /operator-applications/me/history` | 내 신청 이력 조회 | 본인 신청 전체를 최신순으로 조회 |
| `GET /admin/operator-applications` | 운영자 신청 목록 | 관리자만 전체 신청 이력을 최신순으로 조회 |
| `POST /admin/operator-applications/{applicationId}/approval` | 운영자 신청 승인 | 관리자만 승인; 중복 승인 방지 |
| `POST /admin/operator-applications/{applicationId}/rejection` | 운영자 신청 반려 | 관리자만 대기 신청을 사유와 함께 반려 |

배송지는 로그인 회원이 본인 것만 관리한다. `POST /me/addresses`는 `recipientName`(100자), `phone`(30자), `postalCode`(20자), `addressLine1`(255자)의 공백 아닌 문자열과 선택 `addressLine2`(255자), `isDefault`를 받는다. 첫 배송지는 기본으로 지정된다. `PATCH /me/addresses/{addressId}`는 제공한 필드만 수정하며 `isDefault=true`로 기본 배송지를 변경할 수 있다. 현재 기본 배송지에 `false`를 보내도 다른 기본 배송지가 지정되기 전까지 유지한다. 기본 배송지 삭제 시 남은 배송지 중 가장 먼저 등록한 것을 기본으로 지정한다. 다른 회원의 배송지와 없는 배송지는 `404`, 잘못된 입력은 `400`을 반환한다. 목록과 변경 응답에는 배송지 필드와 `createdAt`, `updatedAt`이 포함된다.

운영자 신청은 로그인한 일반 회원만 할 수 있으며 성공 시 `201`과 신청 `id`, `memberId`, `memberEmail`, `status`, `rejectionReason`, `createdAt`, `updatedAt`을 반환한다. `rejectionReason`은 반려 상태에서만 문자열이고 나머지는 `null`이다. 대기 중이거나 승인된 신청은 재신청할 수 없고 `409`를 반환한다. 반려된 회원은 즉시 새 신청을 만들 수 있으며 과거 신청 행은 보존한다. `GET /operator-applications/me`는 가장 최근 본인 신청을 반환하고 이력이 없으면 `404`다. `GET /operator-applications/me/history`는 본인 이력을 최신순 배열로 반환한다. 관리자는 `GET /admin/operator-applications`에서 모든 신청 이력을 최신순으로 조회한다. 대기 신청 승인은 `200`과 `APPROVED` 상태를 반환한다. `POST /admin/operator-applications/{applicationId}/rejection`은 `reason`(공백 아닌 문자열, 입력 최대 500자) JSON을 받아 `200`과 `REJECTED` 상태·사유를 반환한다. 대기가 아닌 신청을 다시 승인하거나 반려하면 `409`, 없는 신청은 `404`, 잘못된 사유는 `400`이다. 관리자 API에 일반 회원이 접근하면 `403`이다. 승인으로 바뀐 역할은 재로그인 후 세션에 적용된다.

### 첫 인증 API의 요청·응답

- `GET /auth/me`는 현재 인증된 세션의 역할만 `{"role":"MEMBER"}` 형태로 반환하며 `Cache-Control: no-store`를 적용한다. 역할은 `MEMBER`, `OPERATOR`, `ADMIN` 중 하나다. 회원 DB나 상품·운영자 신청 목록을 조회하지 않는다. 비로그인은 `401`이며, 프론트엔드는 서버·네트워크 오류를 비로그인으로 판별하지 않고 인증 확인 재시도를 제공한다. 운영자 승인·관리자 역할 변경은 기존대로 재로그인 후 반영한다.

- `POST /auth/signup`은 `email`, `password` JSON을 받는다. 이메일은 공백을 제거하고 소문자로 정규화해 중복을 검사한다. 비밀번호는 8~72자이며 UTF-8 기준 72바이트 이하여야 한다. 성공하면 `201`과 `id`, `email`, `signupPoints`를 반환한다. 중복 이메일은 `409`, 잘못된 입력은 `400`이다.
- `POST /auth/login`은 같은 두 필드를 받아 성공 시 `204`와 세션 쿠키를 반환한다. 잘못된 자격 증명은 `401`이며 어떤 필드가 틀렸는지 구분하지 않는다.
- `POST /auth/demo-login`은 `account`가 `OPERATOR` 또는 `MEMBER`인 JSON을 받는다. 임의 회원 ID는 받지 않는다. 서버는 운영자 ID 1, 일반 회원 ID 2의 현재 역할을 확인하고 기존 로그인과 같은 세션·CSRF 갱신 흐름으로 `204`를 반환한다. 계정이 없거나 역할이 다르거나 체험 로그인이 비활성화된 경우 `503`과 `DEMO_LOGIN_UNAVAILABLE`을 반환한다. 잘못된 `account`는 `400`이다. 일반 실행 환경에서는 `DEMO_LOGIN_ENABLED=false`가 기본값이며 공개 체험 배포 Compose에서 활성화한다.
- `POST /auth/logout`은 성공 시 `204`를 반환한다. 로그인 전후와 로그아웃 후에는 `GET /auth/csrf`로 토큰을 새로 받을 수 있다.
- 변경 요청은 세션 쿠키와 `X-CSRF-TOKEN` 헤더가 필요하다. 토큰이 없거나 틀리면 `403`, 보호된 API에 로그인 없이 접근하면 `401`이다. 오류 본문은 `code`, `message`를 포함한다.

## 고객 API

| 메서드·경로 | 목적 | 주요 규칙 |
| --- | --- | --- |
| `GET /group-buys` | 공동구매 목록·검색 | 공개된 공동구매만 반환; 선택 필터 `q`(제목 키워드), `status`, `phase`, `productId`; 페이지 조회 |
| `GET /group-buys/{groupBuyId}` | 상세·모집 현황 조회 | 목표·최대·현재 결제 완료 수량과 마감 시각 표시 |
| `GET /group-buys/{groupBuyId}/images/{imageId}` | 공개 공동구매 이미지 조회 | 초안은 비공개, 연결 상품의 이미지만 조회 |
| `POST /group-buys/{groupBuyId}/orders` | 수량·사용 포인트·배송지 선택 및 주문 생성 | `OPEN` 상태에서만 허용; 고객별 참여 제한 없음; 최대 판매 수량 안에서 10분간 임시 확보; 본인 배송지만 선택; 중복 요청 방지 키 필요. 서버가 총액과 Toss 결제액을 계산하고 포인트를 확보. Toss 결제액이 0이면 즉시 완료 |
| `POST /orders/{orderId}/toss-confirmation` | Toss 인증 결과 승인 | 주문 소유자·저장 주문번호·Toss 결제액·10분 만료 여부 검증 후 서버가 Toss 승인 API 호출. 승인 성공 시 확보한 포인트를 차감 확정하고 주문 결제 완료 처리 |
| `GET /me/orders` | 내 주문 목록 조회 | 본인 주문만 최신순·페이지 조회; 주문·결제·가상 배송 상태와 상품 이름·대표 이미지 표시 |
| `GET /orders/{orderId}` | 내 주문·결제·취소·배송 상태 조회 | 주문 소유자만 조회; 배송이 시작된 주문은 가상 배송 상태와 다음 전환 예정 시각 반환 |
| `POST /orders/{orderId}/cancellation` | 참여·주문 취소 | 모집 중 또는 성공 후 배송 `REQUESTED` 단계에서 접수; 수락 즉시 현재 결제 수량에서 제외; Toss 취소는 비동기로 완료 가능 |
| `GET /operator/group-buys/{groupBuyId}/orders/settlement-candidates` | 정산 대상 후보 조회 | 해당 운영자만; 성공한 공동구매에서 배송 완료 후 14일이 지나고 환불 대기 중이 아닌 결제 완료 주문의 매출액 조회 |
| `GET /operator/group-buys/{groupBuyId}/orders/refund-exclusions` | 환불 제외 내역 조회 | 해당 운영자만; 결제 완료 후 환불이 끝난 주문의 사유와 수단별 환불액 조회 |
| `GET /me/points` | 사용 가능·확보 중 포인트 조회 | 본인 잔액만 조회 |
| `GET /me/point-transactions` | 포인트 적립·사용·복원 이력 조회 | 본인 이력만 조회 |

주문 생성은 `quantity`, `pointAmount`, `addressId` JSON과 8~100자의 `X-Idempotency-Key` 헤더를 받는다. 같은 회원이 같은 키와 동일한 주문 값으로 재요청하면 기존 주문을 반환하고, 값이 다르면 `409`를 반환한다. 서버는 공동구매의 공개 상태·모집 기간·최대 수량, 본인 배송지, 사용 가능 포인트를 검증한다. 주문에는 가격·상품 이름·대표 이미지 ID·배송지 사본을 저장한다. Toss 결제액이 있으면 `PAYMENT_PENDING`/`PENDING` 상태와 10분 만료 시각을 반환하고 수량·포인트를 확보한다. 포인트 전액 결제는 즉시 `PAID`/`PAID`로 바꾸고 포인트 사용 이력을 남긴다. 만료된 결제 대기 주문은 주기적으로 `EXPIRED`가 되며 확보 수량·포인트를 해제한다. `GET /me/orders`와 운영자 주문 검색은 `page`(0부터), `size`(1~50, 기본 20)의 최신순 페이지 응답이다. 운영자 검색은 선택 필터 `orderId`, `status`를 지원한다.

포인트 조회 응답은 `balance`, `availablePoints`, `reservedPoints`를 반환한다. 거래 이력은 `page`(0부터), `size`(1~50, 기본 20)로 조회하며 각 항목은 `id`, `type`, 부호 있는 `amount`, `createdAt`을 포함한다. 가입 직후에는 3,000점 적립 이력 한 건이 표시된다. 구매 적립은 배송 완료 시 `tossAmount × 1%`의 원 단위 미만을 버려 한 번 기록한다. 포인트 사용분은 제외하며 `tossAmount=0`이면 구매 적립 이력을 만들지 않는다.

`POST /orders/{orderId}/toss-confirmation`은 브라우저 인증 뒤 받은 `paymentKey`, `tossOrderId`, `amount`를 받는다. 서버는 주문 소유자와 저장된 Toss 주문번호·금액을 먼저 대조하고 테스트용 API 개별 연동 시크릿 키로 승인한다. 승인 응답의 결제 키·주문번호·금액·`DONE` 상태를 다시 확인한 뒤 주문 수량과 확보 포인트를 확정한다. 동일한 승인 재시도는 중복 적립·차감하지 않는다. 승인 응답이 유실되면 Toss 주문번호 조회로 실제 결제 상태를 확인해 복구한다. 만료 처리도 원격 결제 상태를 먼저 확인한다. 테스트 키가 설정되지 않았거나 Toss 상태 조회가 일시 실패하면 `503`을 반환하고 결제 대기 주문을 보존한다. 테스트 키가 없어서 실제 승인 요청이 발생할 수 없는 로컬 환경에서는 만료 시 확보 자원을 해제한다.

주문 응답의 `cancellable`은 현재 시각과 공동구매·주문·배송 상태를 반영한다. 모집 중 또는 성공 후 배송 `REQUESTED` 단계의 주문 취소 요청은 본인 주문에만 허용한다. 결제 대기 주문은 원격 상태 확인 후 확보 수량·포인트를 해제한다. 결제 완료 주문은 수락 시 현재 결제 수량에서 즉시 제외한다. 포인트 전액 결제는 바로 복원하고 `CANCELLED`가 된다. Toss 결제는 `CANCEL_REQUESTED`/`CANCEL_PENDING`으로 접수한 뒤 30초 간격으로 원격 전액 취소를 확인·재시도한다. 원격 취소가 확정되면 사용 포인트를 한 번 복원하고 `CANCELLED`가 된다. 성공 후 배송 `REQUESTED` 단계에서 취소하면 배송은 `CANCELLED`가 되며 더 진행되지 않는다. 반복 요청은 기존 상태를 반환한다. 취소 처리 중인 주문은 운영자 주문 검색에서 확인할 수 있다. 주문 응답의 `cancellationReason`은 `CUSTOMER_REQUEST`, `GROUP_BUY_FAILED`, `RETURN_APPROVED` 중 하나이고, `cancellationRequestedAt`, `cancellationCompletedAt`, `refundPolicyId`, `refundPointAmount`, `refundTossAmount`를 함께 반환한다. 결제 대기 중 취소는 `NO_PAYMENT_V1`과 환불 예정액 0, 결제 완료 취소·반품은 `FULL_REFUND_V1`과 해당 주문의 사용 포인트·Toss 결제액을 기록한다. 완료 시각은 실제 원격 취소 확인 후 기록하며 기존 주문의 알 수 없는 이력은 `null`이다.

정산 대상 후보 조회는 `page`(0부터), `size`(1~50, 기본 20)의 페이지 응답이다. 본인 공동구매가 아니면 `404`를 반환한다. `SUCCEEDED` 공동구매에서 주문이 `PAID`, 배송이 `DELIVERED`, 배송 완료 후 14일이 경과하고 반품 상태가 없거나 `REJECTED`인 주문만 표시한다. 각 항목은 `orderId`, `groupBuyId`, `deliveredAt`, `grossOrderAmount`, `pointAmount`, `tossAmount`, `platformFeeRatePercent`, `platformFeeAmount`, `estimatedSellerAmount`를 포함한다. 수수료율은 5%이며 주문 총액에 적용하고 원 미만은 버린다. 공통 포인트는 플랫폼이 부담해 주문 총액에 포함하며 PG 비용은 판매자 정산액에서 빼지 않는다. `estimatedSellerAmount`는 시연용 예상액이며 확정 정산액이나 실제 지급액이 아니다. 이 조회는 지급·잔액·정산 확정 상태를 만들지 않는다.

환불 제외 내역 조회도 동일한 페이지 조건·운영자 소유권 검사를 사용한다. `CANCELLED`이고 결제 완료 후 전액 환불이 끝난 주문만 표시한다. 각 항목은 `orderId`, `groupBuyId`, `cancellationReason`, `cancellationCompletedAt`, `refundPointAmount`, `refundTossAmount`, `totalRefundAmount`를 포함한다. 결제 전 취소·만료와 환불 대기 주문은 포함하지 않는다. 이 금액은 정산 후보에서 제외된 이력이며 이미 지급된 판매자 잔액에서 추가 차감한 금액이 아니다.

### 반품·환불 API

| 메서드·경로 | 목적 | 주요 규칙 |
| --- | --- | --- |
| `POST /orders/{orderId}/return` | 내 주문 전체 반품 요청 | JSON `reason`(공백 아닌 1~500자); 배송 중 언제든, 배송 완료 후 14일 이내; 주문당 1회; 성공 시 주문 응답 |
| `POST /operator/group-buys/{groupBuyId}/orders/{orderId}/return/approval` | 반품 승인 | 해당 공동구매 운영자만; 심사 대기 요청만 승인; Toss 환불은 비동기 재시도 가능 |
| `POST /operator/group-buys/{groupBuyId}/orders/{orderId}/return/rejection` | 반품 반려 | 해당 공동구매 운영자만; JSON `reason`(공백 아닌 1~500자) 필수 |

주문 응답에는 `returnable`, `returnStatus`(`REQUESTED`, `REJECTED`, `REFUND_PENDING`, `REFUNDED` 또는 `null`), `returnReason`, `returnRejectionReason`, `returnRequestedAt`, `deliveredAt`을 포함한다. 다른 회원의 주문과 다른 운영자의 공동구매는 `404`, 허용되지 않은 상태·기한·중복 요청은 `409`, 잘못된 사유는 `400`이다. 반품 승인 시 현재 결제 수량에서 제외하고 배송 진행을 멈춘다. Toss 결제는 `REFUND_PENDING` 상태에서 원격 취소를 재시도하고, 확정 후 사용 포인트 복원과 구매 적립 회수를 한 번만 적용한다. 포인트 전액 결제는 승인 즉시 환불된다.

## 운영자 API

| 메서드·경로 | 목적 | 주요 규칙 |
| --- | --- | --- |
| `POST /operator/products` | 내 상품 등록 | 승인된 운영자만 가능; 이름·설명·카테고리·정가 입력 |
| `GET /operator/products` | 내 상품 목록 조회 | 등록 운영자 본인 상품만 반환 |
| `GET /operator/products/{productId}` | 내 상품 상세 조회 | 등록 운영자만 조회 |
| `PATCH /operator/products/{productId}` | 내 상품 수정 | 등록 운영자만 수정; 공개 이력이 있으면 수정 불가, 단 정가가 없는 기존 상품의 정가 1회 등록은 허용 |
| `DELETE /operator/products/{productId}` | 내 상품 삭제·보관 | 연결 공구가 없으면 삭제; 종료 이력만 있으면 보관; 초안·예약·진행 중 공구가 있으면 `409` |
| `POST /operator/products/{productId}/images` | 상품 이미지 추가 | 등록 운영자만 가능; 대표 이미지와 상세 이미지 구분; 바이너리는 DB에 저장하고 응답은 이미지 ID 반환 |
| `GET /operator/products/{productId}/images/{imageId}` | 내 상품 이미지 조회 | 등록 운영자만 가능; 바이너리와 실제 MIME 유형 반환 |
| `DELETE /operator/products/{productId}/images/{imageId}` | 상품 이미지 삭제 | 등록 운영자만 가능; 공개 상품의 대표 이미지 유지 |
| `POST /operator/group-buys` | 공동구매 초안 생성 | 승인된 운영자의 본인 상품만 연결; 목표 수량·최대 판매 수량·가격·모집 기간 검증; 공개 전 대표 이미지 필요 |
| `GET /operator/group-buys` | 내 공동구매 목록 | 초안과 공개 공동구매 모두 본인 것만 반환 |
| `GET /operator/group-buys/{groupBuyId}` | 내 공동구매 상세 | 등록 운영자만 조회 |
| `PATCH /operator/group-buys/{groupBuyId}` | 내 초안·예약 수정 | 등록 운영자만 가능; `DRAFT` 또는 시작 전 `SCHEDULED`에서 수정 |
| `POST /operator/group-buys/{groupBuyId}/open` | 내 공동구매 모집 시작 | 등록 운영자만 가능; `DRAFT`에서만 허용 |
| `POST /operator/group-buys/{groupBuyId}/schedule` | 모집 시작 예약 | 등록 운영자만 가능; 대표 이미지와 미래의 정각 시작·마감 시각 필요; `DRAFT → SCHEDULED` |
| `DELETE /operator/group-buys/{groupBuyId}` | 초안·예약 삭제 | 등록 운영자만 가능; `DRAFT` 또는 `SCHEDULED`만 삭제 |
| `GET /operator/group-buys/{groupBuyId}/orders` | 내 공동구매 주문 목록·검색 | 등록 운영자만 가능; 선택 필터 `orderId`, `status`; 페이지 조회; 처리 실패 건 식별 |
| `GET /operator/notifications` | 내 운영 알림 목록 조회 | 결제 완료와 목표 수량 도달 알림 반환; 최신순·페이지 조회; 응답에 읽지 않은 알림 수 포함 |
| `PATCH /operator/notifications/{notificationId}` | 내 알림 읽음 처리 | 알림 수신 운영자만 가능; 중복 요청에도 읽음 상태 유지 |

운영 알림 목록은 `notifications` 페이지 응답과 `unreadCount`를 함께 반환한다. 결제 완료 시 해당 공동구매 운영자에게 주문당 `ORDER_PAID`를 한 번 기록한다. 모집 중 결제 완료 수량이 목표에 처음 도달하면 공동구매당 `TARGET_REACHED`를 한 번 기록한다. 알림에는 구매자 연락처·주소를 담지 않으며, 타 운영자의 알림은 조회하거나 읽음 처리할 수 없다.

상품 API는 운영자 본인 상품만 다룬다. `POST /operator/products`는 `name`, `description`, `category`, `regularPrice` JSON을 받아 `201`을 반환한다. 이름은 120자, 설명은 2,000자, 카테고리는 60자 이하의 공백 아닌 문자열이고 정가는 양의 정수 원화 금액이다. 상품 목록·상세 응답에도 `regularPrice`를 반환한다. 마이그레이션 전 상품은 정가를 추정하지 않아 `null`로 반환한다. `GET /operator/products`는 본인 상품 배열을 최신순으로 반환하고, `GET /operator/products/{productId}`는 상세를 반환한다. `PATCH`는 제공한 필드만 수정하며 수정할 항목이 없거나 잘못된 값은 `400`이다. 공개 이력이 있는 상품은 정보 수정을 거절하지만, 정가가 `null`인 기존 상품은 `regularPrice`만 보낸 요청으로 한 번 등록할 수 있다. 그 뒤에는 공개 상품 수정 제한을 다시 적용한다. 다른 운영자의 상품과 없는 상품은 `404`다.

이미지 추가는 `multipart/form-data`의 `file`과 `kind=THUMBNAIL|DETAIL`을 받는다. 파일당 최대 5MB이며 파일 내용의 형식 표식으로 JPEG·PNG·WebP만 허용한다. 대표 이미지는 상품당 하나이고 중복 추가는 `409`다. 성공 시 `201`과 이미지 `id`, `productId`, `kind`, `mimeType`, `sizeBytes`, `url`을 반환한다. 상품 응답의 `thumbnailUrl`과 `detailImageUrls`는 운영자 전용 이미지 조회 경로이며, 이미지 조회·삭제는 해당 상품 소유자만 가능하다. 파일 크기 초과는 `413`, 잘못된 형식은 `400`, 없는 이미지는 `404`다. 공개 공동구매 응답의 이미지 경로는 `/group-buys/{groupBuyId}/images/{imageId}`이며 로그인 없이 조회할 수 있다. 한 번 모집을 시작한 공동구매에 연결된 상품은 정보·이미지를 변경할 수 없다. 기존 상품의 미등록 정가 1회 보완만 예외다. 예약 공동구매가 연결된 상품의 대표 이미지는 예약 중 삭제할 수 없다. 상품 삭제는 `204`, 다른 운영자 또는 이미 보관된 상품은 `404`, 연결된 미종료 공동구매가 있으면 `409 PRODUCT_CHANGE_CONFLICT`다. 종료 이력이 있는 상품은 `archived_at`을 기록해 운영자 상품 목록과 신규 공동구매에서 제외하지만 공개 이력은 유지한다.

`POST /operator/group-buys`는 `productId`, `title`, `unitPrice`, `targetQuantity`, `maxQuantity`, `startsAt`, `endsAt`을 받고 `DRAFT`를 반환한다. 제목은 120자 이하, 가격은 양수, 수량은 `1 <= targetQuantity <= maxQuantity`, 기간은 `startsAt < endsAt`이다. 운영 화면은 한국 시간 기준 매시 정각만 입력한다. `PATCH`는 초안과 시작 전 예약의 제공 필드만 수정하며 상품 변경은 허용하지 않는다. `POST .../schedule`은 대표 이미지가 있고 시작 시각이 미래이며 시작·마감 시각이 매시 정각인 초안만 `SCHEDULED`로 바꾼다. 정각이 아니거나 시작 시각이 지난 예약 요청은 `409 GROUP_BUY_CONFLICT`, 예약된 공구를 정각이 아닌 시각 또는 지난 시작 시각으로 수정하면 `400`이다. 매시 정각 자동 시작 작업이 `OPEN`으로 전환하며, 종료 시각을 지나도록 시작하지 못한 예약은 `DRAFT`로 되돌린다. `OPEN`의 자동 마감도 매시 정각 실행한다. 기존 `POST .../open`은 모집 기간 내 즉시 공개 API로 유지한다. 모집 시작 후 수정·중복 시작과 초안·예약 외 공동구매 삭제는 `409`다. 고객 목록·상세·이미지는 `DRAFT`만 제외하고 `SCHEDULED`는 시작 전 미리보기로 공개한다. `q` 제목 키워드와 `status`, `page`(0부터), `size`(1~50, 기본 20)를 지원하며 `status=DRAFT` 검색은 `400`이다.

모집 종료 후 주기 작업이 `OPEN → CLOSING`으로 바꾸어 신규 주문을 막고 기존 결제 시도는 `주문 생성 시각 + 10분`까지 정리한다. 결제 대기 주문이 모두 승인 또는 만료되면 당시 결제 완료 수량을 `finalPaidQuantity`에 보존하고 `SUCCEEDED` 또는 `FAILED`로 한 번만 판정한다. 실패한 공동구매의 결제 완료 주문은 기존 취소 재시도 흐름에 접수한다. 가상 배송은 성공 시 `REQUESTED`로 시작해 30초 뒤 `IN_TRANSIT`, 다시 30초 뒤 `DELIVERED`가 된다. 배송 완료 시 구매 포인트를 한 번만 적립한다. 운영자 수동 마감 API는 운영 정책이 정해질 때 추가한다.

## 관리자 결제 복구 조회

`GET /admin/order-recovery?page=0&size=20`은 관리자만 호출할 수 있다. 취소·환불 처리 중인 `CANCEL_REQUESTED` 주문과 결제 시도 만료 시각이 지난 `PAYMENT_PENDING` 주문을 복구 시작 시각 순으로 페이지 조회한다. `page`는 0 이상, `size`는 1~50이며 잘못된 값은 `400`, 관리자 외 접근은 `403`이다. 각 항목은 `orderId`, `groupBuyId`, `status`, `returnStatus`, `paymentExpiresAt`, `recoveryStartedAt`, `recoveryAttempts`, `nextRecoveryAttemptAt`, `recoveryErrorCode`, `reviewRequired`를 반환한다. 10회 이상 실패하거나 1시간 이상 복구 중이면 `reviewRequired=true`다. 구매자 정보·배송지·결제 키·원격 오류 본문은 포함하지 않는다. 조회는 자동 재시도 상태를 변경하지 않는다.

## 결제 연동 경계

- 자체 포인트: 가입 시 1회 적립, 배송 완료된 구매에 1회 적립을 기록한다. 적립·복원된 포인트에는 유효기간과 자동 소멸이 없다. 결제에 사용할 포인트는 주문 생성 시 확보하고, Toss 성공 시 차감을 확정한다. 취소·실패 시 확보 해제 또는 사용분 복원을 별도 이력으로 기록한다. 동일 주문의 변동은 중복 적용하지 않는다.
- Toss Payments: 브라우저 인증 후 서버가 주문번호·금액을 대조하고 [결제 승인 API](https://docs.tosspayments.com/reference)를 호출한다. 승인된 `paymentKey`를 저장한다. 취소 시 [결제 취소 API](https://docs.tosspayments.com/guides/v2/cancel-payment)를 호출하고 멱등키를 사용한다.
- 브라우저가 보낸 결제 성공 주장만으로 주문을 `PAID`로 바꾸지 않는다. 서버의 중복 승인·중복 취소 요청도 한 번의 결과로 반영한다. Toss 시크릿 키는 서버에만 보관한다.
- 첫 연동은 카드·간편결제의 테스트 결제만 제공한다. `test_ck`/`test_sk` API 개별 연동 키 쌍을 사용하고, 라이브 키로는 서버가 시작되지 않는다. 가상계좌 등 비동기 결제수단을 추가할 때 별도 웹훅·입금 완료 처리 흐름을 설계한다.

## 응답에 필요한 주요 필드

- 상품: `id`, `name`, `description`, `category`, `thumbnailUrl`, `detailImageUrls`.
- 공동구매: `id`, `productId`, `title`, `unitPrice`, `targetQuantity`, `maxQuantity`, `paidQuantity`, `finalPaidQuantity`, `startsAt`, `endsAt`, `status`.
- 주문: `id`, `groupBuyId`, `productName`, `productThumbnailUrl`, `unitPrice`, `quantity`, `totalPrice`, `pointAmount`, `tossAmount`, `status`, `paymentStatus`, `paymentExpiresAt`, `shipmentStatus`, `nextShipmentTransitionAt`, `shippingAddress`.
- 배송지: `id`, `recipientName`, `phone`, `postalCode`, `addressLine1`, `addressLine2`, `isDefault`. 주문의 `shippingAddress`는 주문 당시 값의 사본이다.
- 운영자 알림: `id`, `type`, `groupBuyId`, `orderId`, `quantity`, `paidQuantity`, `targetQuantity`, `createdAt`, `readAt`. 유형에 해당하는 필드만 채운다. 목록 응답에는 `unreadCount`를 포함한다.
- 포인트 잔액: 음수 가능 `balance`, 0 이상 `availablePoints`, `reservedPoints`; 이력에는 발생 원인과 연결된 회원·주문을 기록한다. 음수 잔액은 새 포인트 사용을 막고 이후 적립으로 먼저 상계한다.
- 금액은 서버가 상품 가격과 수량으로 계산한다. 고객이 보낸 금액을 신뢰하지 않는다.

## 핵심 요청·응답 예시

아래 값은 형식 설명용이며 포인트 적립 설정값이나 실제 주문 데이터를 뜻하지 않는다. 금액 단위는 원이다.

### 공동구매 생성

`POST /operator/group-buys`

```json
{
  "productId": "운영자 본인 상품 ID",
  "title": "공동구매 상품",
  "unitPrice": 10000,
  "targetQuantity": 10,
  "maxQuantity": 30,
  "startsAt": "2027-01-01T10:00:00+09:00",
  "endsAt": "2027-01-02T10:00:00+09:00"
}
```

응답은 생성된 `groupBuyId`와 `DRAFT` 상태를 반환한다. 서버는 목표 수량이 최대 수량보다 크거나 모집 종료 시각이 시작 시각보다 이른 요청을 거절한다.

### 주문 생성

`POST /group-buys/{groupBuyId}/orders`

```json
{
  "quantity": 2,
  "pointAmount": 5000,
  "addressId": "내 배송지 ID"
}
```

서버는 상품 가격 10000원인 경우 `totalPrice=20000`, `pointAmount=5000`, `tossAmount=15000`을 계산한다. 응답에는 내부 `orderId`, Toss에 전달할 `tossOrderId`와 `tossAmount`, 주문·결제 상태, 결제 시도 만료 시각을 포함한다. 포인트 전액 결제에서는 `tossAmount=0`이고 Toss 승인 단계가 없다. 주문 생성 요청에는 재시도 구분을 위한 멱등키가 필요하다.

### Toss 승인

`POST /orders/{orderId}/toss-confirmation`

```json
{
  "paymentKey": "결제창에서 받은 결제 키",
  "tossOrderId": "주문 생성 응답의 Toss 주문번호",
  "amount": 15000
}
```

서버는 로그인 회원의 주문인지 확인하고 저장된 `tossOrderId`·`tossAmount`와 요청값을 대조한 뒤 Toss 승인 API를 호출한다. 승인 성공 시 응답에는 `PAID` 주문 상태를 반환한다. 응답을 받지 못한 재시도는 저장된 주문·Toss 결제 상태를 확인해 중복 승인하지 않는다.
Toss 승인·취소 요청의 `429 Too Many Requests`는 결제 거절이 아닌 일시적 외부 장애로 처리한다. 회원의 승인 요청에는 `503 TOSS_UNAVAILABLE`을 반환하고 결제 대기 주문의 확보 상태를 유지한다. 다음 승인 요청 또는 만료 처리에서 원격 결제 상태를 조회해 승인 완료 여부를 복구한다. 취소 재시도 중 429가 발생하면 `CANCEL_REQUESTED` 상태를 유지하고 다음 주기 작업에서 다시 확인한다.

## 후속 결정

- 배송지 보존 기간.
- 응답 스키마, 페이지네이션, 오류 코드와 HTTP 상태 코드.

## 일반 판매와 공통 주문 API

기존 공동구매 경로는 유지한다. 다음 일반 판매 경로를 추가한다.

| API | 동작 |
| --- | --- |
| `GET /products?page=0&size=20&saleStatus=SELLING` | 일반 판매 공개 이력이 있고 보관되지 않은 상품 페이지; 판매 중지·품절도 상태와 함께 반환 |
| `GET /products/{productId}` | 일반 상품 상세; 미공개·보관 상품은 404 |
| `GET /products/{productId}/images/{imageId}` | 일반 판매 공개 이력과 이미지 소속 확인; 보관 후에도 기존 이미지 제공 |
| `PATCH /operator/products/{productId}/inventory` | 본인 상품의 공통 `stockQuantity`(필수, 0 이상·두 유형 확보 수량 이상) 설정; 일반 판매가·판매 여부와 독립 |
| `PATCH /operator/products/{productId}/sale` | 본인 상품의 `salePrice`(양수), `saleEnabled`(boolean) 필수; `stockQuantity`(0 이상·공통 확보 수량 이상)는 선택, 생략하면 기존 재고 유지 |
| `POST /products/{productId}/orders` | 공구 주문과 동일한 `quantity`, `pointAmount`, `addressId`, `X-Idempotency-Key`; 성공 201 |
| `GET /operator/direct-orders` | 본인 상품의 일반 주문 검색; `orderId`, `status`, `page`, `size` |
| `GET /operator/direct-orders/settlement-candidates` | 일반 주문 정산 예상 후보; page/size |
| `GET /operator/direct-orders/refund-exclusions` | 일반 주문 환불 완료 제외 내역; page/size |
| `POST /operator/direct-orders/{orderId}/return/approval` | 일반 주문 반품 승인 |
| `POST /operator/direct-orders/{orderId}/return/rejection` | 일반 주문 반품 반려; reason 필수 |

상품 응답에 `salePrice`(미설정 null), `saleEnabled`, `stockQuantity`, `reservedQuantity`, `salePublishedAt`(최초 일반 판매 시각)을 추가한다. `stockQuantity`는 일반 구매와 공동구매의 확보 수량을 포함한 공통 남은 판매 재고다. `reservedQuantity`는 두 유형의 결제 대기 수량 합계다. 일반 판매가는 정가와 독립적이다. 최초 판매 시작에는 대표 이미지가 필요하다. 판매 설정은 공개 후에도 변경할 수 있지만 상품 기본 정보·이미지는 고정한다.

주문·정산·환불 제외·관리자 복구 응답에 `productId`, `orderType=GROUP_BUY|DIRECT`를 추가한다. `groupBuyId`는 일반 주문에서 null이다. 알림 응답에도 `productId`를 추가하고 일반 주문 결제 알림의 `groupBuyId`는 null이다. `TARGET_REACHED`는 공구만 생성한다.

`GET /me/orders`, `GET /orders/{orderId}`, Toss 승인, 취소, 고객 반품 신청은 기존 공통 경로를 사용한다. 주문 생성 멱등키는 회원의 두 구매 유형에 걸쳐 유일하다. 동일 키로 다른 유형·상품·공구·수량·포인트·배송지를 요청하면 409다. 판매 중지·품절·재고 부족은 409, 입력 오류는 400, 다른 운영자의 상품 설정과 주문 접근은 404다. 일반 주문도 CSRF와 로그인 검증을 적용한다. 일반 상품 목록·상세·공개 이미지 GET은 비로그인 접근 가능하다.

기존 주문은 마이그레이션으로 GROUP_BUY 유형과 연결 상품을 채운다. 기존 공구·이미지·주문 식별자 및 구매 당시 금액은 바뀌지 않는다. 일반 구매의 배송은 결제 확정 직후 REQUESTED, 공구 배송은 SUCCEEDED 이후 REQUESTED다. 취소·환불 응답과 복구 정책은 공통이다.

공구 목록·상세 응답의 `availableQuantity`는 상품 가용 재고와 공구 잔여 한도 중 작은 값(0 이상)이다. 모집 상태·기간 조건은 별도로 적용한다. 일반 판매가 미설정이거나 일반 판매 중지 상태여도 공구는 상품 재고와 공구 조건을 충족하면 구매할 수 있다. 목표·최대 수량 필드와 기존 주문 API 경로는 유지한다. 재고 설정은 소유자·CSRF를 검사하고, 확보 수량 미만·음수·누락 입력은 400, 타인 상품은 404다.


## 공구 상세의 할인 기준과 연결 상품

공구 목록·상세 및 운영자 공구 응답에 다음 필드를 추가한다. 주문 금액과 공개 범위는 변경하지 않는다.

| 필드 | 의미 |
| --- | --- |
| `regularPrice` | 연결 상품의 등록 정가. 기존 상품의 정가가 없으면 null |
| `salePrice` | 현재 일반 상품 상세가 공개되어 있을 때의 일반 판매가. 미공개·보관 상품은 null |
| `productDetailAvailable` | 일반 판매 시작 이력이 있고 보관되지 않아 `GET /products/{productId}`를 조회할 수 있는지 여부 |

판매 중지·품절이어도 일반 상품 상세는 공개될 수 있다. 이 값은 구매 가능 여부가 아니며, 일반 구매는 상품 상세의 기존 판매·재고 조건을 따른다. 일반 판매가를 설정했어도 최초 판매 전이면 공구 응답에 그 가격과 상세 링크를 노출하지 않는다. 공구 전용·보관 상품도 기존 공구 정보와 등록 정가는 유지한다.

공구 상세 UI는 양수 정가가 공구 단가보다 클 때에만 `정가 대비` 할인 금액과 할인율을 보여 준다. 할인 금액은 `regularPrice - unitPrice`, 할인율은 해당 차액을 정가로 나눈 백분율의 정수 내림이다. 1% 미만이면 0% 배지 대신 할인 금액만 표시한다. 정가가 없거나 공구가와 같거나 낮으면 정가 취소선·할인 표시를 생략한다. `salePrice`는 현재 일반 판매가 비교 및 연결 상품 안내용이며 할인 계산의 기준이나 주문 시점의 가격 스냅샷이 아니다.

프론트엔드는 구버전 응답에서 세 필드가 생략되어도 공구가와 기존 상세를 표시하고 추가 정보만 숨긴다. 새 필드가 제공되면 가격의 양수 안전 정수 여부와 공개 여부의 boolean 타입을 검증한다.


## 일반 상품 상세의 공동구매 내역

`GET /group-buys?productId={id}&page=0&size=20`은 동일 상품에 연결된 공개 공구만 페이지로 반환한다. `productId`는 선택적 양수 정수이며, 잘못된 값은 400, 존재하지 않는 상품은 빈 페이지를 반환한다. 기존 `q`·`status`와 함께 사용하면 모든 조건을 만족하는 공구만 반환한다. `DRAFT`는 항상 제외하고 해당 상태 필터는 400이다. `SCHEDULED`는 공개하며 `status=SCHEDULED`도 지원한다.

상품 필터가 있을 때 모집 기간이 남은 `OPEN`을 먼저, 각 그룹 내에서는 생성 시각·ID 내림차순으로 반환한다. 기간이 지난 `OPEN`은 마감 결과 대기 이력으로 분류한다. 상품 필터가 없으면 기존 생성 시각·ID 내림차순을 유지한다. 상품의 일반 판매 여부가 공구의 공개 조건을 변경하지 않는다.

일반 상품 상세 UI에는 현재 일반 판매가만 표시하며 정가·할인율·할인 금액·정확한 재고 수량을 표시하지 않는다. 판매 중지는 `판매 중지`, 가용 재고가 없으면 `품절`로 표시하고 구매 버튼을 비활성화한다. 수량 입력 단계에서 조회된 일반 상품 가용 재고를 초과하지 않도록 제한하되, 동시 구매에 대한 최종 재고 검증과 확보는 기존 주문 API가 담당한다. 공동구매 이력의 로딩·오류는 일반 구매와 독립적으로 처리한다.

### 공개 목록 상태 필터

`GET /group-buys`의 선택 매개변수 `phase`는 `ONGOING`(진행 중: `OPEN`이고 `endsAt > now`), `UPCOMING`(시작 전: `SCHEDULED`), `CLOSED`(마감: `CLOSING`·`SUCCEEDED`·`FAILED` 또는 `OPEN`이고 `endsAt <= now`)이다. 생략하면 모든 공개 상태를 반환한다. `q`·`status`·`productId`와 교집합으로 적용한다. 종료 경계와 페이지 집계에는 요청 시점의 동일한 서버 시간을 사용하며 정렬은 기존과 같다. 카드의 정확한 상태와 마감 결과는 응답의 `status`로 유지한다.

`GET /products`의 선택 매개변수 `saleStatus`는 `SELLING`(`saleEnabled=true`이고 `stockQuantity > reservedQuantity`), `SOLD_OUT`(`saleEnabled=true`이고 `stockQuantity <= reservedQuantity`), `PAUSED`(`saleEnabled=false`)이다. 생략하면 기존 전체 공개 목록이다. 일반 판매 이력이 없거나 보관된 상품은 제외한다. 각 필터는 배타적이며 페이지 조회·개수에 함께 적용된다. `page`는 0부터, `size`는 1~50(기본 20)이다. 알 수 없는 필터 값은 400이다.

예약 미리보기에는 시작·마감 시각과 이미지를 제공하지만 주문 생성은 실제 `OPEN` 및 모집 기간 조건을 계속 검증한다. 예약의 수정·삭제·자동 시작 동작은 [ADR-0022](adr/0022-2026-12-28-public-scheduled-group-buys.md)를 따른다.
