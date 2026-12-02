-- Pupitre de rattachement : sert tant que le membre n'a pas d'instrument principal attribué
-- (le pupitre de l'instrument principal reste prioritaire).
ALTER TABLE users ADD COLUMN pupitre TEXT; -- clé d'un pupitre de config/organisation.js
