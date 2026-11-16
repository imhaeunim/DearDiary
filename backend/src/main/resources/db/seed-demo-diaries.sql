-- Local preview data for the first active public profile.
DO $$
DECLARE
    target_user uuid;
    diary_id uuid;
    next_order bigint;
    i integer;
    diary_text text;
BEGIN
    SELECT id INTO target_user
    FROM app.users
    WHERE public_id IS NOT NULL AND status = 'ACTIVE'
    ORDER BY CASE WHEN public_id = 'test' THEN 0 ELSE 1 END, created_at
    LIMIT 1;

    IF target_user IS NULL THEN
        RAISE NOTICE 'No active public profile found; demo diaries were not added.';
        RETURN;
    END IF;

    SELECT COALESCE(MAX(sort_order), 0) INTO next_order
    FROM app.album_entries
    WHERE owner_id = target_user;

    FOR i IN 1..27 LOOP
        IF NOT EXISTS (SELECT 1 FROM app.messages WHERE idempotency_key = 'demo-diary-' || lpad(i::text, 2, '0')) THEN
            diary_text := (ARRAY[
                '올해도 네가 웃는 날이 더 많았으면 좋겠어.',
                '따뜻한 봄날처럼 다정한 하루를 보내길 바라.',
                '언제나 네 편이 있다는 걸 잊지 마!',
                '우리 올해는 더 자주 만나서 좋은 추억 만들자.',
                '조금 느려도 괜찮아. 너의 속도로 걸어가면 돼.',
                '오늘의 작은 행복이 오래 기억되기를.',
                '하고 싶은 일 모두 용기 내서 도전해 봐!',
                '힘든 날에는 잠시 쉬어가도 괜찮아.',
                '2026년에도 반짝이는 순간이 가득하길.'
            ])[((i - 1) % 9) + 1];
            diary_id := gen_random_uuid();
            INSERT INTO app.messages (
                id, sender_id, recipient_id, anonymous, body, sender_display_name,
                idempotency_key, created_at
            ) VALUES (
                diary_id, NULL, target_user, true, diary_text,
                '익명의 친구 ' || i, 'demo-diary-' || lpad(i::text, 2, '0'),
                CURRENT_TIMESTAMP - ((27 - i) || ' days')::interval
            );
            INSERT INTO app.album_entries (owner_id, message_id, show_sender_name, sort_order)
            VALUES (target_user, diary_id, true, next_order + i);
        END IF;
    END LOOP;
END $$;
