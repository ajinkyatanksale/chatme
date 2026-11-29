package com.ajinkya.chatme.service;

import com.ajinkya.chatme.common.enums.ContentType;
import com.ajinkya.chatme.dto.message.MessageRequest;
import com.ajinkya.chatme.common.enums.MessageStatus;
import com.ajinkya.chatme.dto.message.Message;
import com.ajinkya.chatme.entity.Room;
import com.ajinkya.chatme.entity.RoomMember;
import com.ajinkya.chatme.entity.RoomWithLastRead;
import com.ajinkya.chatme.entity.User;
import com.ajinkya.chatme.exception.ResourceNotFoundException;
import com.ajinkya.chatme.repository.MessageRepository;
import com.ajinkya.chatme.repository.RoomMemberRepository;
import com.ajinkya.chatme.repository.RoomRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Service
@Slf4j
public class MessageService {

    @Autowired
    MessageRepository messageRepository;

    @Autowired
    RoomRepository roomRepository;

    @Autowired
    RoomMemberRepository roomMemberRepository;

    @Autowired
    TaskExecutor taskExecutor;

    @Async("taskExecutor")
    public CompletableFuture<com.ajinkya.chatme.entity.Message> saveMessageAsync(MessageRequest messageRequest, User user, UUID roomId) {
        if (user == null) {
            return CompletableFuture.completedFuture(null);
        }

        List<RoomWithLastRead> rooms = roomRepository.findRoomsForUser(user.getId());
        RoomWithLastRead roomInfo = rooms.stream()
                .filter(room -> room.room().getId().equals(roomId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Room not found"));

        com.ajinkya.chatme.entity.Message message = com.ajinkya.chatme.entity.Message.builder()
                .content(messageRequest.getContent())
                .room(roomInfo.room())
                .createdAt(new Timestamp(System.currentTimeMillis()))
                .editedAt(new Timestamp(System.currentTimeMillis()))
                .messageStatus(MessageStatus.SENT)
                .contentType(ContentType.valueOf(messageRequest.getContentType()))
                .user(user)
                .build();

        com.ajinkya.chatme.entity.Message savedMessage = messageRepository.save(message);

        return CompletableFuture.completedFuture(savedMessage);
    }

    public List<Message> getMessageHistory(UUID roomId, User user) {
        List<Message> messageList = new ArrayList<>();
        Room room = roomRepository.findById(roomId).orElseThrow(() -> new ResourceNotFoundException("Room not found"));
        RoomMember roomMember = roomMemberRepository.findByRoomAndUser(room, user).orElseThrow(() -> new ResourceNotFoundException("Room member not found"));
        int countOfUnReadMessages = messageRepository.countByRoomAndCreatedAtAfterAndUserNot(room, roomMember.getLastReadAt(), user);
        if (countOfUnReadMessages > 0) {
            CompletableFuture.runAsync(() -> {
                roomMemberRepository.markAsRead(roomId, user.getId());
            }, taskExecutor);

            List<com.ajinkya.chatme.entity.Message> messages = messageRepository.findByRoomOrderByCreatedAtDesc(room, Limit.of(countOfUnReadMessages));
            messages.forEach(message -> {
                Message message1 = Message.builder().messageId(message.getId()).content(message.getContent())
                        .messageStatus(message.getMessageStatus().name())
                        .contentType(message.getContentType().name())
                        .editedAt(message.getEditedAt())
                        .createdAt(message.getCreatedAt())
                        .sender(tranformUser(message.getUser()))
                        .roomId(message.getRoom().getId())
                        .build();
                messageList.add(message1);
            });
        }
        return messageList;
    }

    private com.ajinkya.chatme.dto.userInfo.User tranformUser(User user) {
        return com.ajinkya.chatme.dto.userInfo.User.builder().email(user.getEmail())
                .username(user.getUsername())
                .status(user.getStatus().name())
                .avatarUrl(user.getAvatarUrl())
                .lastSeen(user.getLastSeen()).build();
    }
}