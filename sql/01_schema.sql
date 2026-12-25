-- RightPick JUPAS Database Schema (MySQL 8.0)
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS rightpick_jupas
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE rightpick_jupas;

CREATE TABLE IF NOT EXISTS jupas_calculation_methods (
  calculation_method_id INT PRIMARY KEY,
  name VARCHAR(255) NOT NULL,
  rule_config_json JSON NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS jupas_programmes (
  programme_id INT PRIMARY KEY,
  category_id INT NULL,
  institution VARCHAR(32) NOT NULL,
  jupas_code VARCHAR(16) NOT NULL UNIQUE,
  name_en VARCHAR(255) NULL,
  name_zh VARCHAR(255) NULL,
  calculation_method_id INT NOT NULL,
  upper_quartile DECIMAL(8,3) NULL,
  median DECIMAL(8,3) NULL,
  lower_quartile DECIMAL(8,3) NULL,
  average_score DECIMAL(8,3) NULL,
  status INT DEFAULT 0,
  remark_en TEXT NULL,
  remark_zh TEXT NULL,
  min_requirements_json JSON NULL,
  personality_w TINYINT NULL,
  personality_s TINYINT NULL,
  personality_c TINYINT NULL,
  personality_i TINYINT NULL,
  personality_r TINYINT NULL,
  personality_e TINYINT NULL,
  type VARCHAR(64) NULL,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_institution (institution),
  INDEX idx_category (category_id),
  INDEX idx_method (calculation_method_id),
  INDEX idx_type (type)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS jupas_weights (
  id INT PRIMARY KEY AUTO_INCREMENT,
  jupas_code VARCHAR(16) NOT NULL UNIQUE,
  calculation_method_id INT NULL,
  chi DECIMAL(4,2) DEFAULT 1.00,
  eng DECIMAL(4,2) DEFAULT 1.00,
  math_cp DECIMAL(4,2) DEFAULT 1.00,
  ls_csd DECIMAL(4,2) DEFAULT 1.00,
  math_m1 DECIMAL(4,2) DEFAULT 1.00,
  math_m2 DECIMAL(4,2) DEFAULT 1.00,
  clit DECIMAL(4,2) DEFAULT 1.00,
  liteng DECIMAL(4,2) DEFAULT 1.00,
  chist DECIMAL(4,2) DEFAULT 1.00,
  econ DECIMAL(4,2) DEFAULT 1.00,
  ers DECIMAL(4,2) DEFAULT 1.00,
  geog DECIMAL(4,2) DEFAULT 1.00,
  hist DECIMAL(4,2) DEFAULT 1.00,
  ths DECIMAL(4,2) DEFAULT 1.00,
  bio DECIMAL(4,2) DEFAULT 1.00,
  chem DECIMAL(4,2) DEFAULT 1.00,
  phy DECIMAL(4,2) DEFAULT 1.00,
  extra_weights_json JSON NULL,
  min_chi TINYINT DEFAULT 0,
  min_eng TINYINT DEFAULT 0,
  min_math_cp TINYINT DEFAULT 0,
  min_m1_m2 TINYINT DEFAULT 0,
  min_cat_b TINYINT DEFAULT 0,
  min_cat_c TINYINT DEFAULT 0,
  elective_1 VARCHAR(255) NULL,
  elective_2 VARCHAR(255) NULL,
  elective_3 VARCHAR(255) NULL,
  INDEX idx_weight_code (jupas_code)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS university_grade_scales (
  id INT PRIMARY KEY AUTO_INCREMENT,
  institution VARCHAR(32) NOT NULL,
  jupas_code VARCHAR(16) NOT NULL DEFAULT '',
  dse_grade VARCHAR(16) NOT NULL,
  converted_score DECIMAL(5,2) NOT NULL,
  UNIQUE KEY uk_uni_code_grade (institution, jupas_code, dse_grade)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS university_min_requirements (
  institution VARCHAR(32) PRIMARY KEY,
  min_requirements_json JSON NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS jupas_programme_profiles (
  jupas_code VARCHAR(16) PRIMARY KEY,
  sample_size INT NOT NULL DEFAULT 0,
  graduate_sample_size INT NOT NULL DEFAULT 0,
  attributes_json JSON NOT NULL,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS questionnaire_responses (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  email VARCHAR(255) NOT NULL,
  first_name VARCHAR(64) NOT NULL,
  last_name VARCHAR(64) NOT NULL,
  masked_name VARCHAR(64) NOT NULL,
  university_name VARCHAR(128) NULL,
  sid_prefix VARCHAR(16) NULL,
  programme_full_name VARCHAR(255) NULL,
  jupas_code VARCHAR(16) NULL,
  entry_year VARCHAR(16) NULL,
  year_of_study VARCHAR(32) NULL,
  siblings_count VARCHAR(16) NULL,
  dse_grades_json JSON NOT NULL,
  physics_topics_json JSON NULL,
  interest_fields_json JSON NOT NULL,
  interest_subjects_json JSON NOT NULL,
  uni_opinions_json JSON NULL,
  uni_life_goals_json JSON NULL,
  dept_opinions_json JSON NULL,
  work_priorities_json JSON NOT NULL,
  graduate_section_json JSON NULL,
  personality_w TINYINT NULL,
  personality_s TINYINT NULL,
  personality_c TINYINT NULL,
  personality_i TINYINT NULL,
  personality_r TINYINT NULL,
  personality_e TINYINT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_q_jupas (jupas_code),
  INDEX idx_q_email (email)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS jupas_programmes_draft (
  draft_id BIGINT PRIMARY KEY AUTO_INCREMENT,
  jupas_code VARCHAR(16) NOT NULL,
  source_url VARCHAR(512) NULL,
  review_status ENUM('DRAFT', 'APPROVED', 'REJECTED') NOT NULL DEFAULT 'DRAFT',
  reviewer VARCHAR(64) NULL,
  payload_json JSON NOT NULL,
  diff_summary_json JSON NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  reviewed_at DATETIME NULL,
  INDEX idx_draft_status (review_status),
  INDEX idx_draft_code (jupas_code)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS api_clients (
  id INT PRIMARY KEY AUTO_INCREMENT,
  client_name VARCHAR(128) NOT NULL,
  api_key VARCHAR(128) NOT NULL UNIQUE,
  role ENUM('CLIENT', 'ADMIN') NOT NULL DEFAULT 'CLIENT',
  rate_limit_per_min INT DEFAULT 60,
  is_active TINYINT(1) DEFAULT 1,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS users (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(64) NOT NULL UNIQUE,
  email VARCHAR(255) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  role ENUM('USER', 'ADMIN') NOT NULL DEFAULT 'USER',
  is_active TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS user_sessions (
  token VARCHAR(128) PRIMARY KEY,
  user_id BIGINT NOT NULL,
  role VARCHAR(16) NOT NULL,
  expires_at DATETIME NOT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_session_user (user_id),
  INDEX idx_session_expires (expires_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS user_saved_profiles (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  profile_name VARCHAR(128) NOT NULL,
  payload_json JSON NOT NULL,
  is_last_used TINYINT(1) NOT NULL DEFAULT 0,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_saved_user (user_id),
  INDEX idx_saved_last_used (user_id, is_last_used)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS rate_limit_windows (
  bucket_key VARCHAR(160) NOT NULL,
  window_minute BIGINT NOT NULL,
  hit_count INT NOT NULL DEFAULT 1,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (bucket_key, window_minute),
  INDEX idx_rl_window (window_minute)
) ENGINE=InnoDB;
