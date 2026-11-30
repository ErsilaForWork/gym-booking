-- Public fictional accounts for the opt-in demo profile only.
-- Flyway executes this once, in a transaction; existing rows are never overwritten.
-- Dates are relative to the first application, not to every subsequent startup.
DO $demo$
DECLARE
    demo_password_hash CONSTANT TEXT := '$2a$10$c3CQmO3oNE3BFUQFJoV9JO1rBRXG59B7u1okv7En3bl8J5x9KMp6q';
    accounts CONSTANT JSONB := $users$[
      {"email":"aida.serik@demo.gym.test","firstName":"Аида","lastName":"Серик","nickName":"demo_aida","role":"ROLE_TRAINER"},
      {"email":"daniyar.askar@demo.gym.test","firstName":"Данияр","lastName":"Аскар","nickName":"demo_daniyar","role":"ROLE_TRAINER"},
      {"email":"arina.volkova@demo.gym.test","firstName":"Арина","lastName":"Волкова","nickName":"demo_arina","role":"ROLE_TRAINER"},
      {"email":"timur.sapar@demo.gym.test","firstName":"Тимур","lastName":"Сапар","nickName":"demo_timur","role":"ROLE_TRAINER"},
      {"email":"madina.oral@demo.gym.test","firstName":"Мадина","lastName":"Орал","nickName":"demo_madina","role":"ROLE_TRAINER"},
      {"email":"ruslan.kim@demo.gym.test","firstName":"Руслан","lastName":"Ким","nickName":"demo_ruslan","role":"ROLE_TRAINER"},
      {"email":"aliya.nur@demo.gym.test","firstName":"Алия","lastName":"Нур","nickName":"demo_aliya","role":"ROLE_TRAINER"},
      {"email":"almas.bolat@demo.gym.test","firstName":"Алмас","lastName":"Болат","nickName":"demo_almas","role":"ROLE_STUDENT"},
      {"email":"dana.omar@demo.gym.test","firstName":"Дана","lastName":"Омар","nickName":"demo_dana","role":"ROLE_STUDENT"},
      {"email":"miras.esen@demo.gym.test","firstName":"Мирас","lastName":"Есен","nickName":"demo_miras","role":"ROLE_STUDENT"},
      {"email":"sofia.lee@demo.gym.test","firstName":"София","lastName":"Ли","nickName":"demo_sofia","role":"ROLE_STUDENT"},
      {"email":"arman.toleu@demo.gym.test","firstName":"Арман","lastName":"Толеу","nickName":"demo_arman","role":"ROLE_STUDENT"},
      {"email":"kamila.sadyk@demo.gym.test","firstName":"Камила","lastName":"Садык","nickName":"demo_kamila","role":"ROLE_STUDENT"},
      {"email":"nurlan.abil@demo.gym.test","firstName":"Нурлан","lastName":"Абиль","nickName":"demo_nurlan","role":"ROLE_STUDENT"},
      {"email":"eva.moroz@demo.gym.test","firstName":"Ева","lastName":"Мороз","nickName":"demo_eva","role":"ROLE_STUDENT"}
    ]$users$::JSONB;
    anchor TIMESTAMPTZ := date_trunc('day', CURRENT_TIMESTAMP AT TIME ZONE 'UTC') AT TIME ZONE 'UTC';
    trainer_ids BIGINT[] := ARRAY[]::BIGINT[];
    student_ids BIGINT[] := ARRAY[]::BIGINT[];
    subscription_ids BIGINT[];
    sports_ru TEXT[] := ARRAY['Йога', 'Силовая подготовка', 'Пилатес', 'Бокс', 'Стретчинг', 'Функциональный тренинг', 'Танцевальный фитнес'];
    sports_kk TEXT[] := ARRAY['Йога', 'Күш жаттығулары', 'Пилатес', 'Бокс', 'Созылу жаттығулары', 'Функционалдық жаттығу', 'Би фитнесі'];
    sports_en TEXT[] := ARRAY['Yoga', 'Strength training', 'Pilates', 'Boxing', 'Stretching', 'Functional training', 'Dance fitness'];
    day_offsets INTEGER[] := ARRAY[-14, -11, -8, -5, 2, 5, 8];
    account JSONB;
    user_id_value BIGINT;
    trainer_id_value BIGINT;
    student_id_value BIGINT;
    plan_id_value BIGINT;
    subscription_id_value BIGINT;
    training_id_value BIGINT;
    booking_id_value BIGINT;
    usage_id_value BIGINT;
    trainer_no INTEGER;
    session_no INTEGER;
    participant_no INTEGER;
    starts_at TIMESTAMPTZ;
    ends_at TIMESTAMPTZ;
    booked_at TIMESTAMPTZ;
    changed_at TIMESTAMPTZ;
    completed BOOLEAN;
    attendance_value TEXT;
    wallet_balance NUMERIC;
    held_money NUMERIC;
    unearned_subscription_money NUMERIC;
BEGIN
    -- Do not silently take over a real account, reset its password, or reuse its data.
    IF EXISTS (
        SELECT 1 FROM users u CROSS JOIN jsonb_array_elements(accounts) AS a
        WHERE u.email = a->>'email' OR u.nick_name = a->>'nickName'
    ) THEN
        RAISE EXCEPTION 'Demo seed account collision: one of the documented emails or nicknames already exists. Existing accounts were not changed.';
    END IF;

    FOR account IN SELECT value FROM jsonb_array_elements(accounts)
    LOOP
        INSERT INTO users (email, password_hash, first_name, last_name, nick_name, role,
                           is_verified, created_at, updated_at)
        VALUES (account->>'email', demo_password_hash, account->>'firstName', account->>'lastName',
                account->>'nickName', account->>'role', TRUE, anchor - INTERVAL '25 days', anchor - INTERVAL '25 days')
        RETURNING id INTO user_id_value;

        IF account->>'role' = 'ROLE_TRAINER' THEN
            trainer_ids := array_append(trainer_ids, user_id_value);
            INSERT INTO wallets (user_id, balance) VALUES (user_id_value, 0);
        ELSE
            student_ids := array_append(student_ids, user_id_value);
            INSERT INTO wallets (user_id, balance) VALUES (user_id_value, 100000);
            INSERT INTO wallet_operations (user_id, request_id, kind, amount, balance_after, created_at)
            VALUES (user_id_value, gen_random_uuid(), 'TOP_UP', 100000, 100000, anchor - INTERVAL '24 days');
        END IF;
    END LOOP;

    FOR trainer_no IN 1..7 LOOP
        trainer_id_value := trainer_ids[trainer_no];
        -- Plans apply to the trainer's sessions, as in the current subscription service.
        INSERT INTO subscription_plans (trainer_id, name, description, price, session_count,
                                        validity_days, active, created_at, updated_at)
        VALUES (trainer_id_value, sports_ru[trainer_no] || ': 4 занятия',
                'Демо: 4 посещения занятий этого тренера за 30 дней.', 6000, 4, 30, TRUE,
                anchor - INTERVAL '24 days', anchor - INTERVAL '24 days');
        INSERT INTO subscription_plans (trainer_id, name, description, price, session_count,
                                        validity_days, active, created_at, updated_at)
        VALUES (trainer_id_value, sports_ru[trainer_no] || ': 8 занятий',
                'Демо: 8 посещений занятий этого тренера за 45 дней.', 10000, 8, 45, TRUE,
                anchor - INTERVAL '24 days', anchor - INTERVAL '24 days')
        RETURNING id INTO plan_id_value;

        subscription_ids := ARRAY[]::BIGINT[];
        FOR participant_no IN 1..2 LOOP
            student_id_value := student_ids[1 + ((trainer_no + participant_no - 2) % 8)];
            INSERT INTO student_subscriptions (plan_id, student_id, trainer_id, plan_name, purchased_price,
                                               total_sessions, remaining_sessions, request_id, purchased_at,
                                               activated_at, expires_at)
            VALUES (plan_id_value, student_id_value, trainer_id_value, sports_ru[trainer_no] || ': 8 занятий',
                    10000, 8, 8, gen_random_uuid(), anchor - INTERVAL '23 days',
                    anchor - INTERVAL '23 days', anchor + INTERVAL '22 days')
            RETURNING id INTO subscription_id_value;
            subscription_ids := array_append(subscription_ids, subscription_id_value);
            UPDATE wallets SET balance = balance - 10000 WHERE user_id = student_id_value;
            INSERT INTO subscription_payments (subscription_id, student_id, trainer_id, usage_id,
                                                amount, status, created_at, resolved_at, payment_type)
            VALUES (subscription_id_value, student_id_value, trainer_id_value, NULL, 10000, 'PURCHASED',
                    anchor - INTERVAL '23 days', anchor - INTERVAL '23 days', 'PURCHASE');
        END LOOP;

        FOR session_no IN 1..7 LOOP
            completed := session_no <= 4;
            starts_at := anchor + day_offsets[session_no] * INTERVAL '1 day'
                         + (6 + trainer_no) * INTERVAL '1 hour';
            ends_at := starts_at + INTERVAL '1 hour';
            booked_at := anchor - INTERVAL '23 days' + session_no * INTERVAL '1 minute';
            changed_at := CASE WHEN completed THEN ends_at ELSE booked_at END;
            INSERT INTO trainings (trainer_id, title, description, location, title_kk, title_en,
                                   description_kk, description_en, location_kk, location_en,
                                   start_time, end_time, max_capacity, booked_count, status,
                                   created_at, updated_at, price, rewards_enabled)
            VALUES (trainer_id_value, sports_ru[trainer_no] || ' — занятие ' || session_no,
                    'Демонстрационная групповая тренировка. Подходит для начального и среднего уровня.',
                    'Алматы, демо-зал ' || trainer_no,
                    sports_kk[trainer_no] || ' — сабақ ' || session_no,
                    sports_en[trainer_no] || ' — session ' || session_no,
                    'Бастапқы және орта деңгейге арналған демонстрациялық топтық жаттығу.',
                    'Demonstration group session for beginner and intermediate levels.',
                    'Алматы, демо залы ' || trainer_no, 'Almaty, demo studio ' || trainer_no,
                    starts_at, ends_at, 8 + (trainer_no % 3) * 2, 4,
                    CASE WHEN completed THEN 'COMPLETED' ELSE 'OPEN' END,
                    anchor - INTERVAL '24 days', changed_at, 4000, TRUE)
            RETURNING id INTO training_id_value;

            -- Each trainer has a rotating cohort of 4 distinct students.
            -- Two book with subscriptions; two pay from their wallets.
            FOR participant_no IN 1..4 LOOP
                student_id_value := student_ids[1 + ((trainer_no + participant_no - 2) % 8)];
                attendance_value := CASE WHEN NOT completed THEN 'NOT_MARKED'
                    WHEN participant_no = session_no THEN 'ABSENT' ELSE 'PRESENT' END;
                subscription_id_value := CASE WHEN participant_no <= 2
                    THEN subscription_ids[participant_no] ELSE NULL END;
                INSERT INTO bookings (training_id, student_id, status, attendance, created_at, updated_at,
                                      original_price, discount_percent, paid_amount, subscription_id)
                VALUES (training_id_value, student_id_value, 'CONFIRMED', attendance_value,
                        booked_at, changed_at, 4000, 0,
                        CASE WHEN subscription_id_value IS NULL THEN 4000 ELSE 0 END, subscription_id_value)
                RETURNING id INTO booking_id_value;

                IF subscription_id_value IS NOT NULL THEN
                    UPDATE student_subscriptions SET remaining_sessions = remaining_sessions - 1
                    WHERE id = subscription_id_value;
                    INSERT INTO subscription_usages (subscription_id, booking_id, booking_id_snapshot,
                                                     allocation_slot, training_id, student_id, trainer_id,
                                                     reserved_amount, status, created_at, updated_at)
                    VALUES (subscription_id_value, booking_id_value, booking_id_value, session_no,
                            training_id_value, student_id_value, trainer_id_value, 1250,
                            CASE WHEN completed THEN 'SETTLED' ELSE 'RESERVED' END, booked_at, changed_at)
                    RETURNING id INTO usage_id_value;
                    INSERT INTO subscription_payments (subscription_id, student_id, trainer_id, usage_id,
                                                        amount, status, created_at, resolved_at, payment_type)
                    VALUES (subscription_id_value, student_id_value, trainer_id_value, usage_id_value, 1250,
                            CASE WHEN completed THEN 'SETTLED' ELSE 'RESERVED' END, booked_at,
                            CASE WHEN completed THEN ends_at ELSE NULL END, 'SESSION');
                    IF completed THEN
                        UPDATE wallets SET balance = balance + 1250 WHERE user_id = trainer_id_value;
                    END IF;
                ELSE
                    UPDATE wallets SET balance = balance - 4000 WHERE user_id = student_id_value;
                    INSERT INTO booking_payments (booking_id, training_id, trainer_id, student_id,
                                                  original_price, discount_percent, paid_amount,
                                                  status, created_at, resolved_at)
                    VALUES (booking_id_value, training_id_value, trainer_id_value, student_id_value, 4000, 0, 4000,
                            CASE WHEN completed THEN 'SETTLED' ELSE 'HELD' END, booked_at,
                            CASE WHEN completed THEN ends_at ELSE NULL END);
                    IF completed THEN
                        UPDATE wallets SET balance = balance + 4000 WHERE user_id = trainer_id_value;
                    END IF;
                END IF;

                IF attendance_value = 'PRESENT' THEN
                    INSERT INTO trainer_reward_balances (student_id, trainer_id, stars)
                    VALUES (student_id_value, trainer_id_value, 1)
                    ON CONFLICT (student_id, trainer_id) DO UPDATE
                        SET stars = trainer_reward_balances.stars + 1;
                    INSERT INTO training_feedbacks (training_id, student_id, rating, positive_text,
                                                   improvement_text, created_at, updated_at)
                    VALUES (training_id_value, student_id_value, 4 + ((participant_no + session_no) % 2),
                            'Понятные объяснения и комфортный темп занятия.',
                            'Хотелось бы больше времени на разминку.',
                            ends_at + INTERVAL '15 minutes', ends_at + INTERVAL '15 minutes');
                END IF;
            END LOOP;
        END LOOP;

        FOR participant_no IN 1..4 LOOP
            student_id_value := student_ids[1 + ((trainer_no + participant_no - 2) % 8)];
            INSERT INTO trainer_reviews (trainer_id, student_id, rating, text, created_at, updated_at)
            VALUES (trainer_id_value, student_id_value, 3 + ((trainer_no + participant_no) % 3),
                    'Демо-отзыв: тренер объясняет упражнения и помогает с техникой. Направление: ' || sports_ru[trainer_no] || '.',
                    anchor - INTERVAL '2 days', anchor - INTERVAL '2 days');
        END LOOP;
    END LOOP;

    -- Fail atomically if a future edit breaks the demo's business invariants.
    IF (SELECT count(*) FROM trainings WHERE trainer_id = ANY(trainer_ids)) <> 49
       OR (SELECT count(*) FROM bookings WHERE student_id = ANY(student_ids)) <> 196
       OR (SELECT count(*) FROM training_feedbacks WHERE student_id = ANY(student_ids)) <> 84
       OR (SELECT count(*) FROM trainer_reviews WHERE trainer_id = ANY(trainer_ids)) <> 28
       OR (SELECT count(*) FROM student_subscriptions WHERE student_id = ANY(student_ids)) <> 14 THEN
        RAISE EXCEPTION 'Demo seed counts do not match the documented dataset';
    END IF;
    IF EXISTS (
        SELECT 1 FROM trainings t WHERE t.trainer_id = ANY(trainer_ids)
        AND t.booked_count <> (SELECT count(*) FROM bookings b WHERE b.training_id = t.id AND b.status = 'CONFIRMED')
    ) OR EXISTS (
        SELECT 1 FROM student_subscriptions s WHERE s.student_id = ANY(student_ids)
        AND (s.remaining_sessions <> s.total_sessions - (
            SELECT count(*) FROM subscription_usages u WHERE u.subscription_id = s.id AND u.status IN ('RESERVED', 'SETTLED'))
            OR s.expires_at <= anchor + INTERVAL '9 days')
    ) OR EXISTS (
        SELECT 1 FROM training_feedbacks f JOIN bookings b ON b.training_id = f.training_id AND b.student_id = f.student_id
        JOIN trainings t ON t.id = f.training_id WHERE f.student_id = ANY(student_ids)
        AND (b.attendance <> 'PRESENT' OR t.status <> 'COMPLETED')
    ) THEN
        RAISE EXCEPTION 'Demo seed booking, subscription or feedback inconsistency';
    END IF;
    IF EXISTS (
        SELECT 1 FROM trainer_reward_balances r WHERE r.trainer_id = ANY(trainer_ids)
        AND r.stars <> (SELECT count(*) FROM bookings b JOIN trainings t ON t.id = b.training_id
            WHERE b.student_id = r.student_id AND t.trainer_id = r.trainer_id
            AND t.status = 'COMPLETED' AND b.status = 'CONFIRMED' AND b.attendance = 'PRESENT')
    ) THEN
        RAISE EXCEPTION 'Demo seed attendance rewards are inconsistent';
    END IF;

    -- Student funds = available wallets + held wallet bookings + unearned subscription money.
    SELECT sum(balance) INTO wallet_balance FROM wallets
        WHERE user_id = ANY(trainer_ids || student_ids);
    SELECT coalesce(sum(paid_amount), 0) INTO held_money FROM booking_payments
        WHERE student_id = ANY(student_ids) AND status = 'HELD';
    SELECT sum(s.purchased_price - coalesce((SELECT sum(u.reserved_amount) FROM subscription_usages u
        WHERE u.subscription_id = s.id AND u.status = 'SETTLED'), 0))
    INTO unearned_subscription_money FROM student_subscriptions s WHERE s.student_id = ANY(student_ids);
    IF wallet_balance + held_money + unearned_subscription_money <> 800000 THEN
        RAISE EXCEPTION 'Demo seed financial balances do not conserve the eight student top-ups';
    END IF;
END;
$demo$;
