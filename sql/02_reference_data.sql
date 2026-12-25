-- RightPick JUPAS Reference Data: Calculation Methods, Grade Scales & Minimum Requirements
SET NAMES utf8mb4;
USE rightpick_jupas;

INSERT INTO jupas_calculation_methods (calculation_method_id, name) VALUES
  (1, 'Best 5'),
  (2, 'Best 6'),
  (3, 'Best 4'),
  (4, 'Best 5 只計甲類'),
  (5, 'Best 5 數學與M1/M2只計一科'),
  (6, '3C+2X'),
  (7, 'E+Best4'),
  (8, 'E+Best5'),
  (9, 'E+M+Best3'),
  (10, 'E+M+Best3 + HKUST第6科%'),
  (11, 'E+M+Best3 + 0.2×6th'),
  (12, 'E+M+Best4 + 0.2×7th'),
  (13, 'E+M+M1/M2+Best2'),
  (14, 'E+M+M1/M2+Best3 + 0.2×7th'),
  (15, 'E+M+X+2S + HKUST第6科%'),
  (16, 'E+M+X+2S 最多2科加權 + HKUST第6科%'),
  (17, 'E+M+2X(S)+1S'),
  (18, 'E+M+2X(S)+1S + HKUST第6科%'),
  (19, 'E+M+Sci+Best2'),
  (20, 'E+M/M1/M2+Sci+Best3'),
  (21, 'E+M+Best3 或 E+M+指定科+Best2 + HKUST第6科%'),
  (22, 'C+E+Best3'),
  (23, 'C+E+Best3 + PolyU第6科10%'),
  (24, 'C+E+M+Best2'),
  (25, 'C+Best4'),
  (26, 'M+Best4'),
  (27, 'M+M1/M2+Best3'),
  (28, 'C+E+M+Bio/Chem+Best2 不計M1/M2'),
  (29, 'C+E+M+Bio/Chem+Best1'),
  (30, 'Bio/Chem+Best4'),
  (31, 'Best 5 + PolyU第6科10%'),
  (32, 'Best 5 + 0.5×6th'),
  (33, 'E+C+Best3 + HKUST第6科%'),
  (34, 'E+M+Best4'),
  (35, 'E+M+4S'),
  (36, 'E+M+X(S)+3S'),
  (37, 'E+Best3')
ON DUPLICATE KEY UPDATE name = VALUES(name);

DELETE FROM jupas_calculation_methods WHERE calculation_method_id > 37;

-- DSE Grade Conversion Scales (8.5-point: HKU, CUHK, HKUST, PolyU, CityU; 7-point: HKBU, LU, EdUHK, HKMU)
INSERT INTO university_grade_scales (institution, jupas_code, dse_grade, converted_score) VALUES
  ('HKU','','5**',8.50),('HKU','','5*',7.00),('HKU','','5',5.50),('HKU','','4',4.00),('HKU','','3',3.00),('HKU','','2',2.00),('HKU','','1',1.00),('HKU','','U',0.00),
  ('CUHK','','5**',8.50),('CUHK','','5*',7.00),('CUHK','','5',5.50),('CUHK','','4',4.00),('CUHK','','3',3.00),('CUHK','','2',2.00),('CUHK','','1',1.00),('CUHK','','U',0.00),
  ('HKUST','','5**',8.50),('HKUST','','5*',7.00),('HKUST','','5',5.50),('HKUST','','4',4.00),('HKUST','','3',3.00),('HKUST','','2',2.00),('HKUST','','1',1.00),('HKUST','','U',0.00),
  ('PolyU','','5**',8.50),('PolyU','','5*',7.00),('PolyU','','5',5.50),('PolyU','','4',4.00),('PolyU','','3',3.00),('PolyU','','2',2.00),('PolyU','','1',1.00),('PolyU','','U',0.00),
  ('CityU','','5**',8.50),('CityU','','5*',7.00),('CityU','','5',5.50),('CityU','','4',4.00),('CityU','','3',3.00),('CityU','','2',2.00),('CityU','','1',1.00),('CityU','','U',0.00),
  ('HKBU','','5**',7.00),('HKBU','','5*',6.00),('HKBU','','5',5.00),('HKBU','','4',4.00),('HKBU','','3',3.00),('HKBU','','2',2.00),('HKBU','','1',1.00),('HKBU','','U',0.00),
  ('LU','','5**',7.00),('LU','','5*',6.00),('LU','','5',5.00),('LU','','4',4.00),('LU','','3',3.00),('LU','','2',2.00),('LU','','1',1.00),('LU','','U',0.00),
  ('EdUHK','','5**',7.00),('EdUHK','','5*',6.00),('EdUHK','','5',5.00),('EdUHK','','4',4.00),('EdUHK','','3',3.00),('EdUHK','','2',2.00),('EdUHK','','1',1.00),('EdUHK','','U',0.00),
  ('HKMU','','5**',7.00),('HKMU','','5*',6.00),('HKMU','','5',5.00),('HKMU','','4',4.00),('HKMU','','3',3.00),('HKMU','','2',2.00),('HKMU','','1',1.00),('HKMU','','U',0.00)
ON DUPLICATE KEY UPDATE converted_score = VALUES(converted_score);

-- General Minimum Entrance Requirements
INSERT INTO university_min_requirements (institution, min_requirements_json) VALUES
  ('HKU',   '{"CHI":3,"ENG":3,"MATH_CP":2,"CSD":"Attained","ELECTIVE_COUNT":2,"ELECTIVE_MIN":3}'),
  ('CUHK',  '{"CHI":3,"ENG":3,"MATH_CP":2,"CSD":"Attained","ELECTIVE_COUNT":2,"ELECTIVE_MIN":3}'),
  ('HKUST', '{"CHI":3,"ENG":3,"MATH_CP":2,"CSD":"Attained","ELECTIVE_COUNT":2,"ELECTIVE_MIN":3}'),
  ('PolyU', '{"CHI":3,"ENG":3,"MATH_CP":2,"CSD":"Attained","ELECTIVE_COUNT":2,"ELECTIVE_MIN":3}'),
  ('CityU', '{"CHI":3,"ENG":3,"MATH_CP":2,"CSD":"Attained","ELECTIVE_COUNT":2,"ELECTIVE_MIN":3}'),
  ('HKBU',  '{"CHI":3,"ENG":3,"MATH_CP":2,"CSD":"Attained","ELECTIVE_COUNT":2,"ELECTIVE_MIN":3}'),
  ('LU',    '{"CHI":3,"ENG":3,"MATH_CP":2,"CSD":"Attained","ELECTIVE_COUNT":2,"ELECTIVE_MIN":3}'),
  ('EdUHK', '{"CHI":3,"ENG":3,"MATH_CP":2,"CSD":"Attained","ELECTIVE_COUNT":2,"ELECTIVE_MIN":2}'),
  ('HKMU',  '{"CHI":3,"ENG":3,"MATH_CP":2,"CSD":"Attained","ELECTIVE_COUNT":2,"ELECTIVE_MIN":2}')
ON DUPLICATE KEY UPDATE min_requirements_json = VALUES(min_requirements_json);


-- Default API Clients (replace keys in production)
INSERT INTO api_clients (client_name, api_key, role, rate_limit_per_min, is_active) VALUES
  ('Web Frontend Default', 'rp-client-dev-key-2026', 'CLIENT', 120, 1),
  ('Admin Console Key', 'rp-admin-dev-key-2026', 'ADMIN', 300, 1)
ON DUPLICATE KEY UPDATE
  role = VALUES(role),
  rate_limit_per_min = VALUES(rate_limit_per_min),
  is_active = VALUES(is_active);

-- Default Demo Accounts (PBKDF2-HMAC-SHA256; change passwords before production launch)
-- admin   / Admin@2026   (ADMIN)
-- student / Student@2026 (USER)
INSERT INTO users (username, email, password_hash, role, is_active) VALUES
  ('admin', 'admin@rightpick.local', 'pbkdf2_sha256$100000$a1b2c3d4e5f60718293a4b5c6d7e8f90$afeb8a899b9b9ad785e25c99d9185388a2f86a689c40dd01e936e28962a6a1f0', 'ADMIN', 1),
  ('student', 'student@rightpick.local', 'pbkdf2_sha256$100000$102132435465768798a9bacbdcedfe0f$cedbadf4faa4e6ba5542a815b681b4f739f773333234beead48d9e9fe2b1608b', 'USER', 1)
ON DUPLICATE KEY UPDATE
  role = VALUES(role),
  is_active = VALUES(is_active);
