package com.ajinkya.chatme.repository;

import com.ajinkya.chatme.entity.Message;
import com.ajinkya.chatme.entity.Room;
import com.ajinkya.chatme.entity.User;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MessageRepository extends JpaRepository<Message, UUID> {
    List<Message> findByRoomOrderByCreatedAtDesc(Room room, Limit limit);
    int countByRoomAndCreatedAtAfterAndUserNot(Room room, Timestamp lastReadAt, User user);
    Optional<Message> findTopByRoomIdOrderByCreatedAtDesc(UUID roomId);
}
