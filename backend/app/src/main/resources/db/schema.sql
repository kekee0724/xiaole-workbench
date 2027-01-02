CREATE TABLE IF NOT EXISTS executive_employees (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(40) NOT NULL,
  floor INT NOT NULL,
  duty VARCHAR(60) NOT NULL,
  status VARCHAR(20) NOT NULL,
  task VARCHAR(200) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  reminder_count INT NOT NULL DEFAULT 0,
  reminded_at DATETIME(3) DEFAULT NULL,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_executive_employees_name (name),
  KEY idx_executive_employees_floor_order (floor, sort_order, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS lottery_entries (
  id BIGINT NOT NULL AUTO_INCREMENT,
  platform VARCHAR(16) NOT NULL DEFAULT 'weibo',
  organizer VARCHAR(120) NOT NULL DEFAULT '',
  title VARCHAR(200) NOT NULL,
  prize VARCHAR(200) NOT NULL DEFAULT '',
  prize_value DOUBLE DEFAULT NULL,
  url VARCHAR(1000) NOT NULL DEFAULT '',
  requirements VARCHAR(300) NOT NULL DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT 'todo',
  starred BIT(1) NOT NULL DEFAULT b'0',
  draw_at DATETIME(3) DEFAULT NULL,
  deadline_at DATETIME(3) DEFAULT NULL,
  entered_at DATETIME(3) DEFAULT NULL,
  result_note VARCHAR(500) NOT NULL DEFAULT '',
  notes VARCHAR(1000) NOT NULL DEFAULT '',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_lottery_entries_updated (updated_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 知识库 RAG 模块（额外新增，不占每日模块名额）
CREATE TABLE IF NOT EXISTS knowledge_documents (
  id BIGINT NOT NULL AUTO_INCREMENT,
  title VARCHAR(200) NOT NULL,
  doc_type VARCHAR(20) NOT NULL,
  file_name VARCHAR(255) NOT NULL,
  file_size_bytes BIGINT NOT NULL,
  page_count INT NOT NULL,
  file_hash VARCHAR(64) NOT NULL,
  status VARCHAR(20) NOT NULL,
  chunk_count INT NOT NULL DEFAULT 0,
  parent_chunk_count INT NOT NULL DEFAULT 0,
  child_chunk_count INT NOT NULL DEFAULT 0,
  ingestion_duration_ms BIGINT NOT NULL DEFAULT 0,
  access_scope VARCHAR(32) NOT NULL DEFAULT 'public',
  text_layer_coverage DOUBLE NOT NULL DEFAULT 0,
  garbled_rate DOUBLE NOT NULL DEFAULT 0,
  ocr_triggered BIT(1) NOT NULL DEFAULT b'0',
  ocr_pages INT NOT NULL DEFAULT 0,
  duplicate_of_id BIGINT DEFAULT NULL,
  duplicate_rejection_note VARCHAR(300) NOT NULL DEFAULT '',
  source_module VARCHAR(40) NOT NULL DEFAULT '',
  business_ref_type VARCHAR(40) NOT NULL DEFAULT '',
  business_ref_id BIGINT DEFAULT NULL,
  review_note VARCHAR(500) NOT NULL DEFAULT '',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_knowledge_documents_file_hash (file_hash),
  KEY idx_knowledge_documents_status_scope (status, access_scope, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS knowledge_chunks (
  id BIGINT NOT NULL AUTO_INCREMENT,
  document_id BIGINT NOT NULL,
  parent_chunk_id BIGINT DEFAULT NULL,
  chunk_level VARCHAR(16) NOT NULL,
  chunk_index INT NOT NULL,
  page_start INT NOT NULL,
  page_end INT NOT NULL,
  token_count INT NOT NULL,
  chunk_strategy VARCHAR(80) NOT NULL,
  content_type VARCHAR(16) NOT NULL DEFAULT 'text',
  content VARCHAR(6000) NOT NULL,
  content_hash VARCHAR(64) NOT NULL,
  embedding_json JSON NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_knowledge_chunks_doc_hash (document_id, content_hash),
  KEY idx_knowledge_chunks_doc_level (document_id, chunk_level, page_start),
  KEY idx_knowledge_chunks_parent (parent_chunk_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ingestion_jobs (
  id BIGINT NOT NULL AUTO_INCREMENT,
  document_id BIGINT NOT NULL,
  stage VARCHAR(20) NOT NULL,
  progress_percent INT NOT NULL DEFAULT 0,
  attempt_no INT NOT NULL DEFAULT 1,
  total_pages INT NOT NULL DEFAULT 0,
  processed_pages INT NOT NULL DEFAULT 0,
  ocr_pages INT NOT NULL DEFAULT 0,
  batch_size INT NOT NULL DEFAULT 32,
  rate_limit_per_min INT NOT NULL DEFAULT 60,
  error_message VARCHAR(500) NOT NULL DEFAULT '',
  stage_trace JSON NOT NULL,
  started_at DATETIME(3) DEFAULT NULL,
  finished_at DATETIME(3) DEFAULT NULL,
  duration_ms BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_ingestion_jobs_doc_stage (document_id, stage, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 规则引擎与流程引擎模块（额外新增，不占每日模块名额）
CREATE TABLE IF NOT EXISTS rule_definitions (
  id BIGINT NOT NULL AUTO_INCREMENT,
  code VARCHAR(80) NOT NULL,
  name VARCHAR(120) NOT NULL,
  category VARCHAR(40) NOT NULL DEFAULT 'general',
  description VARCHAR(500) NOT NULL DEFAULT '',
  enabled BIT(1) NOT NULL DEFAULT b'1',
  conflict_strategy VARCHAR(24) NOT NULL DEFAULT 'FIRST_MATCH',
  active_version INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_rule_definitions_code (code),
  KEY idx_rule_definitions_category (category, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rule_versions (
  id BIGINT NOT NULL AUTO_INCREMENT,
  definition_id BIGINT NOT NULL,
  version_no INT NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
  conditions_json JSON NOT NULL,
  actions_json JSON NOT NULL,
  priority INT NOT NULL DEFAULT 100,
  conflict_strategy VARCHAR(24) NOT NULL DEFAULT 'FIRST_MATCH',
  change_note VARCHAR(300) NOT NULL DEFAULT '',
  published_at DATETIME(3) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_rule_versions_def_ver (definition_id, version_no),
  KEY idx_rule_versions_status (status, definition_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rule_execution_logs (
  id BIGINT NOT NULL AUTO_INCREMENT,
  rule_code VARCHAR(80) NOT NULL,
  version_no INT NOT NULL,
  rule_name VARCHAR(120) NOT NULL DEFAULT '',
  matched BIT(1) NOT NULL DEFAULT b'0',
  conflict_strategy VARCHAR(24) NOT NULL DEFAULT 'FIRST_MATCH',
  input_json JSON NOT NULL,
  explanations_json JSON NOT NULL,
  actions_json JSON NOT NULL,
  reason VARCHAR(500) NOT NULL DEFAULT '',
  business_type VARCHAR(40) NOT NULL DEFAULT '',
  business_id VARCHAR(80) NOT NULL DEFAULT '',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_rule_execution_logs_code_time (rule_code, created_at, id),
  KEY idx_rule_execution_logs_business (business_type, business_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS workflow_definitions (
  id BIGINT NOT NULL AUTO_INCREMENT,
  code VARCHAR(80) NOT NULL,
  name VARCHAR(120) NOT NULL,
  description VARCHAR(500) NOT NULL DEFAULT '',
  version INT NOT NULL DEFAULT 1,
  nodes_json JSON NOT NULL,
  enabled BIT(1) NOT NULL DEFAULT b'1',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_workflow_definitions_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS workflow_instances (
  id BIGINT NOT NULL AUTO_INCREMENT,
  definition_code VARCHAR(80) NOT NULL,
  business_type VARCHAR(40) NOT NULL,
  business_id VARCHAR(80) NOT NULL,
  title VARCHAR(200) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'RUNNING',
  current_node_key VARCHAR(60) NOT NULL DEFAULT '',
  variables_json JSON NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  started_by VARCHAR(60) NOT NULL DEFAULT 'demo-employee-01',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_workflow_instances_status (status, id),
  KEY idx_workflow_instances_business (business_type, business_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS workflow_tasks (
  id BIGINT NOT NULL AUTO_INCREMENT,
  instance_id BIGINT NOT NULL,
  node_key VARCHAR(60) NOT NULL,
  node_name VARCHAR(120) NOT NULL,
  assignee VARCHAR(60) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  approve_mode VARCHAR(20) NOT NULL DEFAULT 'SINGLE',
  action VARCHAR(20) NOT NULL DEFAULT '',
  comment VARCHAR(500) NOT NULL DEFAULT '',
  idempotency_key VARCHAR(120) NOT NULL DEFAULT '',
  reminder_count INT NOT NULL DEFAULT 0,
  last_reminded_at DATETIME(3) DEFAULT NULL,
  due_at DATETIME(3) DEFAULT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_workflow_tasks_status_assignee (status, assignee, id),
  KEY idx_workflow_tasks_instance (instance_id, node_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS workflow_task_history (
  id BIGINT NOT NULL AUTO_INCREMENT,
  instance_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  actor VARCHAR(60) NOT NULL DEFAULT '',
  action VARCHAR(30) NOT NULL,
  comment VARCHAR(500) NOT NULL DEFAULT '',
  idempotency_key VARCHAR(120) NOT NULL DEFAULT '',
  detail_json JSON NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_workflow_task_history_instance (instance_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ruleflow_integration_events (
  id BIGINT NOT NULL AUTO_INCREMENT,
  event_type VARCHAR(60) NOT NULL,
  source_module VARCHAR(40) NOT NULL,
  business_type VARCHAR(40) NOT NULL,
  business_id VARCHAR(80) NOT NULL DEFAULT '',
  payload_json JSON NOT NULL,
  status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
  result_note VARCHAR(500) NOT NULL DEFAULT '',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_ruleflow_events_type (event_type, id),
  KEY idx_ruleflow_events_business (business_type, business_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 向量看板模块（原 18 面板第 3 个）：原文脱敏 + TF-IDF 稀疏向量倒排索引
CREATE TABLE IF NOT EXISTS vector_docs (
  id BIGINT NOT NULL AUTO_INCREMENT,
  hash VARCHAR(64) NOT NULL,
  source VARCHAR(200) DEFAULT NULL,
  conversation_id VARCHAR(300) DEFAULT NULL,
  company VARCHAR(200) DEFAULT NULL,
  contact VARCHAR(200) DEFAULT NULL,
  job_title VARCHAR(300) DEFAULT NULL,
  city VARCHAR(100) DEFAULT NULL,
  salary VARCHAR(100) DEFAULT NULL,
  jd MEDIUMTEXT,
  sender VARCHAR(30) DEFAULT NULL,
  ts VARCHAR(40) DEFAULT NULL,
  text MEDIUMTEXT NOT NULL,
  tf MEDIUMTEXT NOT NULL,
  ingested_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_vector_docs_hash (hash),
  KEY idx_vector_docs_conv_ts (conversation_id, ts, id),
  KEY idx_vector_docs_ts_id (ts, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS vector_terms (
  term VARCHAR(64) NOT NULL,
  df INT NOT NULL,
  idf DOUBLE NOT NULL,
  PRIMARY KEY (term),
  KEY idx_vector_terms_df (df)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS vector_postings (
  id BIGINT NOT NULL AUTO_INCREMENT,
  term VARCHAR(64) NOT NULL,
  doc_id BIGINT NOT NULL,
  w DOUBLE NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_vector_postings_term_doc (term, doc_id),
  KEY idx_vector_postings_term (term),
  KEY idx_vector_postings_doc (doc_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS vector_meta (
  k VARCHAR(80) NOT NULL,
  v VARCHAR(500) NOT NULL,
  PRIMARY KEY (k)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 外包看板模块（原 18 面板第 4 个）：外包登记记录
CREATE TABLE IF NOT EXISTS outsourcing_records (
  id BIGINT NOT NULL AUTO_INCREMENT,
  occurred_date VARCHAR(10) NOT NULL,
  occurred_time VARCHAR(5) DEFAULT NULL,
  model VARCHAR(20) NOT NULL,
  task_type VARCHAR(20) NOT NULL,
  summary VARCHAR(500) NOT NULL,
  source VARCHAR(200) NOT NULL DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '进行中',
  result VARCHAR(1000) NOT NULL DEFAULT '',
  new_session BIT(1) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_outsourcing_records_date (occurred_date, occurred_time, id),
  KEY idx_outsourcing_records_model_status (model, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 智能代理模块（原 18 面板第 5 个）：离线脚本模型 + 工具调用环 + trace
CREATE TABLE IF NOT EXISTS agent_applications (
  id BIGINT NOT NULL AUTO_INCREMENT,
  company VARCHAR(100) NOT NULL,
  role VARCHAR(100) NOT NULL,
  status VARCHAR(100) NOT NULL,
  next_step VARCHAR(500) NOT NULL DEFAULT '',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_agent_applications_company (company)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS agent_runs (
  id BIGINT NOT NULL AUTO_INCREMENT,
  mode VARCHAR(16) NOT NULL,
  question VARCHAR(500) NOT NULL,
  matched_company VARCHAR(100) DEFAULT NULL,
  answer VARCHAR(2000) NOT NULL,
  tool_calls INT NOT NULL DEFAULT 0,
  trace_json TEXT NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_agent_runs_mode (mode, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 微信看板模块（原 18 面板第 6 个，开源脱敏版）：只存 SnapshotSource 快照，不接真实微信
CREATE TABLE IF NOT EXISTS messaging_snapshots (
  id BIGINT NOT NULL AUTO_INCREMENT,
  source_name VARCHAR(100) NOT NULL,
  captured_at DATETIME(3) NOT NULL,
  conversation_count INT NOT NULL DEFAULT 0,
  message_count INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_messaging_snapshots_captured (captured_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS messaging_conversations (
  id BIGINT NOT NULL AUTO_INCREMENT,
  snapshot_id BIGINT NOT NULL,
  external_key VARCHAR(64) NOT NULL,
  title VARCHAR(100) NOT NULL,
  unread_count INT NOT NULL DEFAULT 0,
  last_message_preview VARCHAR(500) NOT NULL DEFAULT '',
  last_message_at DATETIME(3) DEFAULT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_messaging_conversations_snapshot (snapshot_id, sort_order, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS messaging_messages (
  id BIGINT NOT NULL AUTO_INCREMENT,
  conversation_id BIGINT NOT NULL,
  direction VARCHAR(16) NOT NULL,
  sender_label VARCHAR(50) NOT NULL,
  content VARCHAR(1000) NOT NULL,
  sent_at DATETIME(3) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_messaging_messages_conversation (conversation_id, sort_order, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
