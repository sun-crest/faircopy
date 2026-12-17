package faircopy.search.draft;

import faircopy.identity.OrgId;
import faircopy.identity.UserId;
import faircopy.search.SearchResults;
import java.util.UUID;

/** 工作区搜索，限一个项目但可以跨该项目版本。 编辑者与项目管理员按节点合并草稿和快照，内部读者只查快照。门户读模型不能依赖这个包。 */
public interface DraftSearch {

  SearchResults search(OrgId orgId, UserId actor, UUID projectId, String query);
}
