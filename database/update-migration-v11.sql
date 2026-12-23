-- Repairs only the original broken sample admin hash from the previous salespro.sql.
-- It leaves the account unchanged if its password has already been changed.
USE salespro;
UPDATE users
SET password_hash='pbkdf2$210000$+fwdILKcG34ZEtNa+lpuiA==$OKDmQWrI4arn8HfAOuYF2S8S1VhWDyAud+fDnd1IZX0='
WHERE username='admin'
  AND password_hash='pbkdf2$210000$eI+uyL6eR64uqbiEuUq9nw==$kJ1tX9Ek8fHhXBjFRWwX+6oAQC6Lo8E8EQVAqFZWc38U=';
