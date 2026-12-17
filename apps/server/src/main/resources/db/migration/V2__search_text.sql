-- PostgreSQL 的 simple 配置把连续汉字当成一个词元，导致“门户”搜不到“发布之后门户只显示公开内容”。
-- 索引和查询共用这个函数：把连续汉字拆成相邻二元组，其余字符原样保留。
-- 只对前 2 万字符做二元组，避免长正文生成过大的 tsvector；整篇原文仍由调用方单独写入向量。
create or replace function faircopy_search_text(raw text)
returns text
language sql
immutable
parallel safe
as $$
  with pieces as (
    select m[1] as token, n as ord
    from regexp_matches(left(coalesce(raw, ''), 20000), '[一-鿿]+|[^一-鿿]+', 'g')
      with ordinality as u(m, n)
  ),
  expanded as (
    select ord,
      case
        when token ~ '^[一-鿿]{2,}$' then (
          select string_agg(substr(token, i, 2), ' ' order by i)
          from generate_series(1, char_length(token) - 1) as i
        )
        else token
      end as piece
    from pieces
  ),
  sequenced as (
    select ord, piece, lag(piece) over (order by ord) as prev
    from expanded
  )
  select btrim(regexp_replace(coalesce(string_agg(
    case
      -- 紧挨着的 '-' 必须贴在后面的词上，websearch 才能把它当成排除。
      when ord > 1 and piece ~ '^[一-鿿]' and prev ~ '-$' then piece
      when ord > 1 then ' ' || piece
      else piece
    end,
    '' order by ord), ''), '[[:space:]]+', ' ', 'g'))
  from sequenced
$$;

-- 页面标题也进入检索向量。整篇原文的 simple 向量保留完整英文和短词，
-- 二元组向量只取前 2 万字符，补上中文子串匹配。
alter table node_draft drop column search_vector;
alter table node_draft add column search_vector tsvector
  generated always as (
    to_tsvector('simple', title || ' ' || plain_text)
    || to_tsvector('simple', faircopy_search_text(title || ' ' || plain_text))
  ) stored;
create index node_draft_search_idx on node_draft using gin (search_vector);

alter table node_snapshot drop column search_vector;
alter table node_snapshot add column search_vector tsvector
  generated always as (
    to_tsvector('simple', title || ' ' || plain_text)
    || to_tsvector('simple', faircopy_search_text(title || ' ' || plain_text))
  ) stored;
create index node_snapshot_search_idx on node_snapshot using gin (search_vector);

-- 操作没有独立标题列，plain_text 已含 method、path、operationId、summary、description 和 tag。
alter table operation_draft drop column search_vector;
alter table operation_draft add column search_vector tsvector
  generated always as (
    to_tsvector('simple', plain_text)
    || to_tsvector('simple', faircopy_search_text(plain_text))
  ) stored;
create index operation_draft_search_idx on operation_draft using gin (search_vector);

alter table operation_snapshot drop column search_vector;
alter table operation_snapshot add column search_vector tsvector
  generated always as (
    to_tsvector('simple', plain_text)
    || to_tsvector('simple', faircopy_search_text(plain_text))
  ) stored;
create index operation_snapshot_search_idx on operation_snapshot using gin (search_vector);