-- 지원자가 제출 버튼을 누른 시각(클라이언트 값)을 남긴다. null 허용이고 이전 이미지는 이 컬럼을 무시한다.
ALTER TABLE public.recruiting_application
    ADD COLUMN client_requested_at TIMESTAMP WITH TIME ZONE;

COMMENT ON COLUMN public.recruiting_application.client_requested_at IS
    '지원자가 제출을 누른 시각. 클라이언트가 서버 시각(serverTime)에 경과 시간을 더해 보낸 값이다. 분쟁 근거와 마감 유예 조정용이고 마감 판정에는 쓰지 않는다. 판정은 submitted_at(서버 도착 시각)으로 한다.';

COMMENT ON COLUMN public.recruiting_application.submitted_at IS
    '제출 시각. V2 제출은 요청이 서버에 도착한 시각이고 마감 판정에 쓴 값이다.';
