-- 操作详情：导入端口提取的参数、请求体与响应，随操作草稿保存并在发布时冻结复制。
alter table operation_draft add column detail_json text not null default '{}';
alter table operation_snapshot add column detail_json text not null default '{}';
