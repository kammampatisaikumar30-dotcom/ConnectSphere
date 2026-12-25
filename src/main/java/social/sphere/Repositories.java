package social.sphere;

import java.util.*;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.*;

interface Accounts extends JpaRepository<Account, Long> {
  Optional<Account> findByHandle(String handle);

  Slice<Account> findByHandleContainingOrDisplayNameContainingIgnoreCase(
      String handle, String name, Pageable page);
}

interface Circles extends JpaRepository<Circle, Long> {
  Slice<Circle> findByNameContainingIgnoreCase(String name, Pageable page);
}

interface Memberships extends JpaRepository<Membership, Long> {
  boolean existsByMemberAndCircle(Account member, Circle circle);

  long countByCircle(Circle circle);

  void deleteByMemberAndCircle(Account member, Circle circle);
}

interface Follows extends JpaRepository<Follow, Long> {
  boolean existsByMemberAndTarget(Account member, Account target);

  long countByMember(Account member);

  long countByTarget(Account target);

  void deleteByMemberAndTarget(Account member, Account target);

  List<Follow> findByTarget(Account target, Pageable page);

  List<Follow> findByMember(Account member, Pageable page);
}

interface Posts extends JpaRepository<Post, Long> {
  @Query(
      """
select p from Post p left join p.original o
where p.hidden=false and (o is null or o.hidden=false)
and (:author is null or p.author.id=:author)
and (:circle is null or p.circle.id=:circle)
and (lower(p.body) like lower(concat('%',:term,'%')) escape '!'
     or lower(o.body) like lower(concat('%',:term,'%')) escape '!')
and (:scope='all'
  or (:scope='saved' and exists(select b.id from Bookmark b where b.post=p and b.member=:viewer))
  or (:scope='feed' and (p.author=:viewer
     or exists(select f.id from Follow f where f.member=:viewer and f.target=p.author)
     or exists(select m.id from Membership m where m.member=:viewer and m.circle=p.circle))))
order by p.id desc
""")
  Slice<Post> timeline(
      Account viewer, String scope, String term, Long author, Long circle, Pageable page);
}

interface Remarks extends JpaRepository<Remark, Long> {
  List<Remark> findByPostOrderByIdAsc(Post post, Pageable page);

  long countByPost(Post post);
}

interface Reactions extends JpaRepository<Reaction, Long> {
  boolean existsByMemberAndPost(Account member, Post post);

  long countByPost(Post post);

  void deleteByMemberAndPost(Account member, Post post);
}

interface Bookmarks extends JpaRepository<Bookmark, Long> {
  boolean existsByMemberAndPost(Account member, Post post);

  void deleteByMemberAndPost(Account member, Post post);
}

interface Notices extends JpaRepository<Notice, Long> {
  @Modifying
  @Query("update Notice n set n.seen=true where n.recipient=:recipient")
  void readAll(Account recipient);
  List<Notice> findByRecipientOrderByIdDesc(Account recipient, Pageable page);

  long countByRecipientAndSeenFalse(Account recipient);
}

interface Chats extends JpaRepository<Chat, Long> {
  @Query(
      """
      select c from Chat c where
      (c.sender=:viewer and (:peer is null or c.recipient.id=:peer)) or
      (c.recipient=:viewer and (:peer is null or c.sender.id=:peer))
      order by c.id desc
      """)
  List<Chat> history(Account viewer, Long peer, Pageable page);
}
