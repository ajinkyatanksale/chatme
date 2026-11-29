package com.ajinkya.chatme.service;

import com.ajinkya.chatme.common.enums.ContentType;
import com.ajinkya.chatme.common.enums.MessageStatus;
import com.ajinkya.chatme.common.enums.RoomType;
import com.ajinkya.chatme.dto.message.MessageRequest;
import com.ajinkya.chatme.dto.room.GetRoomMetaDataResponse;
import com.ajinkya.chatme.dto.room.RoomInfo;
import com.ajinkya.chatme.entity.*;
import com.ajinkya.chatme.exception.ResourceNotFoundException;
import com.ajinkya.chatme.repository.MessageRepository;
import com.ajinkya.chatme.repository.RoomMemberRepository;
import com.ajinkya.chatme.repository.RoomRepository;
import com.ajinkya.chatme.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
public class RoomService {

    @Autowired
    RoomRepository roomRepository;

    @Autowired
    RoomMemberRepository roomMemberRepository;

    @Autowired
    MessageRepository messageRepository;

    @Autowired
    UserRepository userRepository;

    @Transactional
    public Room createGroup(String name, RoomType roomType, User user, List<UUID> members) {
        Room room = Room.builder()
                .name(name)
                .roomType(roomType)
                .createdBy(user)
                .createdAt(new Timestamp(System.currentTimeMillis()))
                .build();
        room = roomRepository.save(room);
        RoomMember roomMember = RoomMember.builder()
                .room(room)
                .role("ADMIN")
                .lastReadAt(new Timestamp(System.currentTimeMillis()))
                .user(user)
                .joinedAt(new Timestamp(System.currentTimeMillis()))
                .build();
        UUID roomId = room.getId();
        members.forEach(memberId -> {
            Optional<User> targetUser = userRepository.findById(memberId);
            targetUser.orElseThrow(() -> new ResourceNotFoundException("User not found to create chat with"));
            joinRoom(roomId, targetUser.get());
        });
        roomMemberRepository.save(roomMember);
        return room;
    }

    public boolean joinRoom(UUID roomId, User user) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new IllegalArgumentException("Room not found"));
        RoomMember roomMember = RoomMember.builder()
                .room(room)
                .role("MEMBER")
                .lastReadAt(new Timestamp(System.currentTimeMillis()))
                .user(user)
                .joinedAt(new Timestamp(System.currentTimeMillis()))
                .build();
        roomMember = roomMemberRepository.save(roomMember);
        return roomMember.getId() != null;
    }

    public List<RoomInfo> getRoomsCreatedByUser(User user) {
        List<Room> listOfRooms = roomRepository.findByCreatedBy(user);
        List<RoomInfo> roomInfoList = new ArrayList<>();
        listOfRooms.forEach(room -> {
            RoomInfo.RoomInfoBuilder roomInfo = RoomInfo.builder()
                    .roomId(room.getId())
                    .roomType(room.getRoomType().name())
                    .name(room.getName())
                    .createdBy(room.getCreatedBy().getUsername())
                    .createdAt(room.getCreatedAt())
                    .unReadCount(0);

            Optional<Message> getLastMessageInRoom = messageRepository.findTopByRoomIdOrderByCreatedAtDesc(room.getId());

            if (getLastMessageInRoom.isPresent()) {
                com.ajinkya.chatme.dto.message.Message message = com.ajinkya.chatme.dto.message.Message.builder()
                        .messageId(getLastMessageInRoom.get().getId()).content(getLastMessageInRoom.get().getContent())
                        .messageStatus(getLastMessageInRoom.get().getMessageStatus().name())
                        .contentType(getLastMessageInRoom.get().getContentType().name())
                        .editedAt(getLastMessageInRoom.get().getEditedAt())
                        .createdAt(getLastMessageInRoom.get().getCreatedAt())
                        .sender(tranformUser(getLastMessageInRoom.get().getUser()))
                        .roomId(getLastMessageInRoom.get().getRoom().getId())
                        .build();

                roomInfo.latestMessageInRoom(message);
            }
            roomInfoList.add(roomInfo.build());
        });
        return roomInfoList;
    }

    public List<RoomInfo> getAllRoomsForUser(User user) {
        List<RoomWithLastRead> listOfRooms = roomRepository.findRoomsForUser(user.getId());
        List<RoomInfo> roomInfoList = new ArrayList<>();
        listOfRooms.forEach(room -> {
            RoomInfo.RoomInfoBuilder roomInfoBuilder = RoomInfo.builder()
                    .roomId(room.room().getId())
                    .roomType(room.room().getRoomType().name())
                    .createdBy(room.room().getCreatedBy().getUsername())
                    .createdAt(room.room().getCreatedAt())
                    .roomAvatarUrl(room.room().getAvatarUrl());

            if (room.room().getRoomType() == RoomType.DM) {
                List<RoomMember> roomMember = roomMemberRepository.findRecipientIdsByRoomId(room.room().getId(), user.getId());
                if (roomMember.size() == 1) {
                    roomInfoBuilder.name(roomMember.getFirst().getUser().getEmail());
                } else {
                    throw new IllegalStateException("The room is not a DM");
                }
            } else {
                roomInfoBuilder.name(room.room().getName());
            }

            Optional<Message> getLastMessageInRoom = messageRepository.findTopByRoomIdOrderByCreatedAtDesc(room.room().getId());

            if (getLastMessageInRoom.isPresent()) {
                com.ajinkya.chatme.dto.message.Message message = com.ajinkya.chatme.dto.message.Message.builder()
                        .messageId(getLastMessageInRoom.get().getId()).content(getLastMessageInRoom.get().getContent())
                        .messageStatus(getLastMessageInRoom.get().getMessageStatus().name())
                        .contentType(getLastMessageInRoom.get().getContentType().name())
                        .editedAt(getLastMessageInRoom.get().getEditedAt())
                        .createdAt(getLastMessageInRoom.get().getCreatedAt())
                        .sender(tranformUser(getLastMessageInRoom.get().getUser()))
                        .roomId(getLastMessageInRoom.get().getRoom().getId())
                        .build();

                roomInfoBuilder.latestMessageInRoom(message);
            }

            int count = messageRepository.countByRoomAndCreatedAtAfterAndUserNot(room.room(), room.lastReadAt(), user);
            roomInfoList.add(roomInfoBuilder.unReadCount(count).build());
        });
        return roomInfoList;
    }

    public String findUserAndCreateDM(User user, UUID receiverUserId, MessageRequest message) {
    Room room = createGroup(null, RoomType.DM, user, List.of(receiverUserId));
        com.ajinkya.chatme.entity.Message message1 = com.ajinkya.chatme.entity.Message.builder()
                .messageStatus(MessageStatus.DELIVERED)
                .room(room)
                .createdAt(new Timestamp(System.currentTimeMillis()))
                .content(message.getContent())
                .contentType(ContentType.valueOf(message.getContentType()))
                .editedAt(new Timestamp(System.currentTimeMillis()))
                .user(user)
                .build();
        messageRepository.save(message1);

        return "DM created successfully";
    }

    public GetRoomMetaDataResponse getRoomInfoByRoomId(UUID roomId) {

        List<RoomMember> memberList = roomMemberRepository.findMembersByRoomId(roomId);

        List<com.ajinkya.chatme.dto.userInfo.User> rommMembersList = memberList.stream().map(roomMember -> com.ajinkya.chatme.dto.userInfo.User.builder()
                .userId(roomMember.getUser().getId())
                .email(roomMember.getUser().getEmail())
                .name(roomMember.getUser().getName())
                .status(roomMember.getUser().getStatus().name())
                .userHandle(roomMember.getUser().getUserHandle())
                .avatarUrl(roomMember.getUser().getAvatarUrl())
                .lastSeen(roomMember.getUser().getLastSeen())
                .mobileNumber(roomMember.getUser().getMobileNumber())
                .build()).toList();

        return GetRoomMetaDataResponse.builder().roomMemberList(rommMembersList).build();
    }

    private com.ajinkya.chatme.dto.userInfo.User tranformUser(User user) {
        return com.ajinkya.chatme.dto.userInfo.User.builder().email(user.getEmail())
                .username(user.getUsername())
                .status(user.getStatus().name())
                .avatarUrl(user.getAvatarUrl())
                .lastSeen(user.getLastSeen()).build();
    }
}
