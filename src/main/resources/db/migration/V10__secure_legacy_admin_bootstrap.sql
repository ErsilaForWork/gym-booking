UPDATE users
SET password_hash = '!ADMIN_BOOTSTRAP_REQUIRED!',
    updated_at = CURRENT_TIMESTAMP
WHERE role = 'ROLE_ADMIN'
  AND password_hash = '$2a$10$EWReu8wOzPTkp512EwTe2OWfrLX/8AVWUppy2HbVl9jWK5/64Q3y.';
