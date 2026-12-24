package com.chatappbackend.backend.service.user;

import com.chatappbackend.backend.dto.auth.ChangePasswordRequestDTO;
import com.chatappbackend.backend.dto.user.UserRequestDTO;
import com.chatappbackend.backend.dto.user.UserResponseDTO;
import com.chatappbackend.backend.dto.user.UserStatusEventDTO;
import com.chatappbackend.backend.entity.FriendRequest;
import com.chatappbackend.backend.entity.User;
import com.chatappbackend.backend.exception.BadRequestException;
import com.chatappbackend.backend.exception.ResourceNotFoundException;
import com.chatappbackend.backend.mapper.UserMapper;
import com.chatappbackend.backend.repository.FriendRequestRepository;
import com.chatappbackend.backend.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class UserServiceImplTest {
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private FriendRequestRepository friendRequestRepository;
    @Mock
    private SimpMessagingTemplate messagingTemplate;
    @Mock
    private UserMapper userMapper;

    private UserServiceImpl userService;
    User user;
    UserRequestDTO userRequestDTO;
    List<User> searchList;

    @TempDir
    private Path tempDir;

    @Captor
    private ArgumentCaptor<UserStatusEventDTO> userStatusEventDTOArgumentCaptor;

    @BeforeEach
    void setUp(){
        userService = new UserServiceImpl(userRepository, passwordEncoder, friendRequestRepository, messagingTemplate, userMapper);

        user = new User();
        user.setId(1L);

        userRequestDTO = new UserRequestDTO();

        searchList = new ArrayList<>();
    }

    //Method: getUserById

    @Test
    void getUserById_throws_when_user_not_found(){
        Long userId = user.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> userService.getUserById(userId));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(userMapper, never()).toUserResponseDTO(any(User.class));
    }

    @Test
    void getUserById_returns_user_successfully(){
        Long userId = user.getId();

        UserResponseDTO responseDTO = new UserResponseDTO();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.getUserById(userId);

        assertSame(responseDTO, result);

        verify(userRepository).findById(userId);
        verify(userMapper).toUserResponseDTO(user);
    }

    //Method: updateProfile

    @Test
    void updateProfile_throws_when_user_not_found(){
        Long userId = user.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> userService.updateProfile(userId, userRequestDTO));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(userRepository, never()).save(any(User.class));
        verify(userMapper, never()).toUserResponseDTO(any(User.class));
    }

    @Test
    void updateProfile_keeps_name_when_name_is_null(){
        user.setName("UserName");
        userRequestDTO.setName(null);

        Long userId = user.getId();
        String originalName = user.getName();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(originalName, user.getName());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_keeps_name_when_name_is_blank(){
        user.setName("UserName");
        userRequestDTO.setName(" ");

        Long userId = user.getId();
        String originalName = user.getName();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(originalName, user.getName());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_updates_name_when_name_is_valid(){
        user.setName("UserOldName");
        userRequestDTO.setName("UserNewName");

        Long userId = user.getId();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(userRequestDTO.getName(), user.getName());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_keeps_surname_when_surname_is_null(){
        user.setSurname("UserSurname");
        userRequestDTO.setSurname(null);

        Long userId = user.getId();
        String originalSurname = user.getSurname();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(originalSurname, user.getSurname());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_keeps_surname_when_surname_is_blank(){
        user.setSurname("UserSurname");
        userRequestDTO.setSurname(" ");

        Long userId = user.getId();
        String originalSurname = user.getSurname();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(originalSurname, user.getSurname());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_updates_surname_when_surname_is_valid(){
        user.setSurname("UserOldSurname");
        userRequestDTO.setSurname("UserNewSurname");

        Long userId = user.getId();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(userRequestDTO.getSurname(), user.getSurname());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_keeps_nickname_when_nickname_is_null(){
        user.setNickname("UserNickname");
        userRequestDTO.setNickname(null);

        Long userId = user.getId();
        String originalNickname = user.getNickname();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(originalNickname, user.getNickname());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_updates_nickname_when_nickname_is_provided(){
        user.setNickname("UserNickname");
        userRequestDTO.setNickname("UserNewNickname");

        Long userId = user.getId();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(userRequestDTO.getNickname(), user.getNickname());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_keeps_phone_number_when_phone_number_is_null(){
        user.setPhoneNumber("+355691234567");
        userRequestDTO.setPhoneNumber(null);

        Long userId = user.getId();
        String originalPhoneNumber = user.getPhoneNumber();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(originalPhoneNumber, user.getPhoneNumber());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_clears_phone_number_when_phone_number_is_blank(){
        user.setPhoneNumber("+355691234567");
        userRequestDTO.setPhoneNumber(" ");

        Long userId = user.getId();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertNull(user.getPhoneNumber());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfile_updates_phone_number_when_phone_number_is_valid(){
        user.setPhoneNumber("+355691234567");
        userRequestDTO.setPhoneNumber("+355697654321");

        Long userId = user.getId();
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfile(userId, userRequestDTO);

        assertSame(responseDTO, result);
        assertEquals(userRequestDTO.getPhoneNumber(), user.getPhoneNumber());

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    //Method: searchUsers

    @Test
    void searchUsers_searches_by_email_when_search_term_contains_at(){
        Long userId = user.getId();
        String searchTerm = "example@email.com";

        User searchedUser = new User();
        searchedUser.setId(2L);

        UserResponseDTO userResponseDTO = mock(UserResponseDTO.class);

        searchList.add(searchedUser);

        when(userRepository.findByEmailContainingIgnoreCase(searchTerm)).thenReturn(searchList);
        when(userMapper.toUserResponseDTO(searchedUser)).thenReturn(userResponseDTO);

        List<UserResponseDTO> resultList = userService.searchUsers(searchTerm, userId);

        assertEquals(1, resultList.size());
        assertSame(userResponseDTO, resultList.getFirst());

        verify(userRepository).findByEmailContainingIgnoreCase(searchTerm);
        verify(userRepository, never()).searchByNicknameOrName(anyString());
        verify(userMapper).toUserResponseDTO(searchedUser);
    }

    @Test
    void searchUsers_searches_by_nickname_or_name_when_search_term_has_no_at(){
        Long userId = user.getId();
        String searchTerm = "NameNickname";

        User searchedUser = new User();
        searchedUser.setId(2L);

        UserResponseDTO userResponseDTO = mock(UserResponseDTO.class);

        searchList.add(searchedUser);

        when(userRepository.searchByNicknameOrName(searchTerm)).thenReturn(searchList);
        when(userMapper.toUserResponseDTO(searchedUser)).thenReturn(userResponseDTO);

        List<UserResponseDTO> resultList = userService.searchUsers(searchTerm, userId);

        assertEquals(1, resultList.size());
        assertSame(userResponseDTO, resultList.getFirst());

        verify(userRepository, never()).findByEmailContainingIgnoreCase(anyString());
        verify(userRepository).searchByNicknameOrName(searchTerm);
        verify(userMapper).toUserResponseDTO(searchedUser);
    }

    @Test
    void searchUsers_excludes_current_user_when_current_user_is_in_results(){
        Long userId = user.getId();
        String searchTermNameNickname = "Na";

        User user1 = new User();
        user1.setId(2L);

        User user2 = new User();
        user2.setId(userId);

        User user3 = new User();
        user3.setId(3L);

        searchList.addAll(List.of(user1, user2, user3));

        UserResponseDTO userResponseDTO1 = mock(UserResponseDTO.class);
        UserResponseDTO userResponseDTO3 = mock(UserResponseDTO.class);

        when(userRepository.searchByNicknameOrName(searchTermNameNickname)).thenReturn(searchList);
        when(userMapper.toUserResponseDTO(user1)).thenReturn(userResponseDTO1);
        when(userMapper.toUserResponseDTO(user3)).thenReturn(userResponseDTO3);

        List<UserResponseDTO> resultListNameNickname = userService.searchUsers(searchTermNameNickname, userId);

        assertEquals(2, resultListNameNickname.size());
        assertSame(userResponseDTO1, resultListNameNickname.getFirst());
        assertSame(userResponseDTO3, resultListNameNickname.get(1));

        verify(userRepository, never()).findByEmailContainingIgnoreCase(anyString());
        verify(userRepository).searchByNicknameOrName(searchTermNameNickname);
        verify(userMapper).toUserResponseDTO(user1);
        verify(userMapper, never()).toUserResponseDTO(user2);
        verify(userMapper).toUserResponseDTO(user3);
    }

    @Test
    void searchUsers_returns_empty_list_when_only_current_user_is_found(){
        Long userId = user.getId();
        String searchTerm = "NameNickname";

        User searchedUser = new User();
        searchedUser.setId(userId);

        searchList.add(searchedUser);

        when(userRepository.searchByNicknameOrName(searchTerm)).thenReturn(searchList);

        List<UserResponseDTO> resultList = userService.searchUsers(searchTerm, userId);

        assertTrue(resultList.isEmpty());

        verify(userRepository, never()).findByEmailContainingIgnoreCase(anyString());
        verify(userRepository).searchByNicknameOrName(searchTerm);
        verify(userMapper, never()).toUserResponseDTO(any(User.class));
    }

    @Test
    void searchUsers_returns_empty_list_when_no_users_found(){
        Long userId = user.getId();
        String searchTermNameNickname = "NameNickname";

        when(userRepository.searchByNicknameOrName(searchTermNameNickname)).thenReturn(searchList);

        List<UserResponseDTO> resultListNameNickname = userService.searchUsers(searchTermNameNickname, userId);

        assertTrue(resultListNameNickname.isEmpty());

        verify(userRepository).searchByNicknameOrName(searchTermNameNickname);
        verify(userRepository, never()).findByEmailContainingIgnoreCase(anyString());
        verify(userMapper, never()).toUserResponseDTO(any(User.class));
    }

    //Method: updateProfilePicture

    @Test
    void updateProfilePicture_throws_when_user_not_found(){
        Long userId = user.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        MultipartFile file = mock(MultipartFile.class);

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> userService.updateProfilePicture(userId, file));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(userRepository, never()).save(any(User.class));
        verify(userMapper, never()).toUserResponseDTO(any(User.class));
    }

    @Test
    void updateProfilePicture_throws_when_filename_is_null(){
        Long userId = user.getId();
        MultipartFile file = mock(MultipartFile.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(file.getOriginalFilename()).thenReturn(null);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> userService.updateProfilePicture(userId, file));

        assertEquals("Invalid file", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(userRepository, never()).save(any(User.class));
        verify(userMapper, never()).toUserResponseDTO(any(User.class));
    }

    @Test
    void updateProfilePicture_throws_when_filename_is_blank(){
        Long userId = user.getId();
        byte[] content = "image-bytes".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", " ", "image/png", content);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> userService.updateProfilePicture(userId, file));

        assertEquals("Invalid file", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(userRepository, never()).save(any(User.class));
        verify(userMapper, never()).toUserResponseDTO(any(User.class));
    }

    @Test
    void updateProfilePicture_saves_file_without_extension_when_filename_has_no_dot(){
        ReflectionTestUtils.setField(userService, "directoryName", tempDir + "/");

        Long userId = user.getId();
        byte[] content = "image-bytes".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "avatar", "image/png", content);
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfilePicture(userId, file);

        String generatedName = user.getProfilePicture().substring("uploads/avatars/".length());
        Path savedFile = tempDir.resolve("avatars").resolve(generatedName);

        assertSame(responseDTO, result);
        assertTrue(user.getProfilePicture().startsWith("uploads/avatars/"));
        assertFalse(generatedName.contains("."));
        assertTrue(Files.exists(savedFile));

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfilePicture_removes_special_characters_from_extension(){
        ReflectionTestUtils.setField(userService, "directoryName", tempDir + "/");

        Long userId = user.getId();
        byte[] content = "image-bytes".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "avatar.p#n g", "image/png", content);
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfilePicture(userId, file);

        String generatedName = user.getProfilePicture().substring("uploads/avatars/".length());

        assertSame(responseDTO, result);
        assertTrue(generatedName.endsWith(".png"));
        assertFalse(generatedName.contains("#"));
        assertFalse(generatedName.contains(" "));
        assertTrue(Files.exists(tempDir.resolve("avatars").resolve(generatedName)));

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfilePicture_saves_file_when_avatars_directory_already_exists() throws IOException {
        ReflectionTestUtils.setField(userService, "directoryName", tempDir + "/");
        Files.createDirectories(tempDir.resolve("avatars"));

        Long userId = user.getId();
        byte[] content = "image-bytes".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", content);
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfilePicture(userId, file);

        String generatedName = user.getProfilePicture().substring("uploads/avatars/".length());
        Path savedFile = tempDir.resolve("avatars").resolve(generatedName);

        assertSame(responseDTO, result);
        assertTrue(Files.exists(savedFile));
        assertArrayEquals(content, Files.readAllBytes(savedFile));

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    @Test
    void updateProfilePicture_throws_when_file_cannot_be_saved() throws IOException {
        ReflectionTestUtils.setField(userService, "directoryName", tempDir + "/");

        Long userId = user.getId();
        MultipartFile file = mock(MultipartFile.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(file.getOriginalFilename()).thenReturn("avatar.png");
        when(file.getInputStream()).thenThrow(new IOException("Disk error"));

        BadRequestException exception = assertThrows(BadRequestException.class, () -> userService.updateProfilePicture(userId, file));

        assertEquals("Failed to save file", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(userRepository, never()).save(any(User.class));
        verify(userMapper, never()).toUserResponseDTO(any(User.class));
    }

    @Test
    void updateProfilePicture_saves_file_and_updates_profile_picture_successfully() throws IOException {
        ReflectionTestUtils.setField(userService, "directoryName", tempDir + "/");

        Long userId = user.getId();
        byte[] content = "image-bytes".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", content);
        UserResponseDTO responseDTO = mock(UserResponseDTO.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserResponseDTO(user)).thenReturn(responseDTO);

        UserResponseDTO result = userService.updateProfilePicture(userId, file);

        String generatedName = user.getProfilePicture().substring("uploads/avatars/".length());
        Path savedFile = tempDir.resolve("avatars").resolve(generatedName);

        assertSame(responseDTO, result);
        assertTrue(user.getProfilePicture().startsWith("uploads/avatars/"));
        assertTrue(user.getProfilePicture().endsWith(".png"));
        assertTrue(Files.exists(savedFile));
        assertArrayEquals(content, Files.readAllBytes(savedFile));

        verify(userRepository).findById(userId);
        verify(userRepository).save(user);
        verify(userMapper).toUserResponseDTO(user);
    }

    //Method: changePassword

    @Test
    void changePassword_throws_when_user_not_found(){
        Long userId = user.getId();

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ChangePasswordRequestDTO changePasswordRequest = mock(ChangePasswordRequestDTO.class);

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> userService.changePassword(userId, changePasswordRequest));

        assertEquals("User not found", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void changePassword_throws_when_old_password_is_wrong(){
        user.setPasswordHash("hashPassword");

        Long userId = user.getId();
        String hashPassword = user.getPasswordHash();

        ChangePasswordRequestDTO changePasswordRequest = new ChangePasswordRequestDTO();
        changePasswordRequest.setOldPassword("oldPassword");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(changePasswordRequest.getOldPassword(), hashPassword)).thenReturn(false);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> userService.changePassword(userId, changePasswordRequest));

        assertEquals("Old password is wrong", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(passwordEncoder).matches(changePasswordRequest.getOldPassword(), hashPassword);
        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void changePassword_throws_when_confirmed_password_does_not_match_new_password(){
        user.setPasswordHash("hashPassword");

        Long userId = user.getId();
        String hashPassword = user.getPasswordHash();

        ChangePasswordRequestDTO changePasswordRequest = new ChangePasswordRequestDTO();
        changePasswordRequest.setOldPassword("oldPassword");
        changePasswordRequest.setConfirmedPassword("password");
        changePasswordRequest.setNewPassword("password123");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(changePasswordRequest.getOldPassword(), hashPassword)).thenReturn(true);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> userService.changePassword(userId, changePasswordRequest));

        assertEquals("Confirm password does not mach new password", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(passwordEncoder).matches(changePasswordRequest.getOldPassword(), hashPassword);
        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void changePassword_throws_when_new_password_is_shorter_than_8_characters(){
        user.setPasswordHash("hashPassword");

        Long userId = user.getId();
        String hashPassword = user.getPasswordHash();

        ChangePasswordRequestDTO changePasswordRequest = new ChangePasswordRequestDTO();
        changePasswordRequest.setOldPassword("oldPassword");
        changePasswordRequest.setConfirmedPassword("1234567");
        changePasswordRequest.setNewPassword("1234567");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(changePasswordRequest.getOldPassword(), hashPassword)).thenReturn(true);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> userService.changePassword(userId, changePasswordRequest));

        assertEquals("Password length must be 8 characters or more", exception.getMessage());

        verify(userRepository).findById(userId);
        verify(passwordEncoder).matches(changePasswordRequest.getOldPassword(), hashPassword);
        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void changePassword_updates_password_successfully(){
        user.setPasswordHash("hashPassword");

        Long userId = user.getId();
        String hashPassword = user.getPasswordHash();
        String newHash = "newHashPassword";

        ChangePasswordRequestDTO changePasswordRequest = new ChangePasswordRequestDTO();
        changePasswordRequest.setOldPassword("oldPassword");
        changePasswordRequest.setConfirmedPassword("password");
        changePasswordRequest.setNewPassword("password");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(changePasswordRequest.getOldPassword(), hashPassword)).thenReturn(true);
        when(passwordEncoder.encode(changePasswordRequest.getNewPassword())).thenReturn(newHash);

        userService.changePassword(userId, changePasswordRequest);

        assertEquals(newHash, user.getPasswordHash());

        verify(userRepository).findById(userId);
        verify(passwordEncoder).matches(changePasswordRequest.getOldPassword(), hashPassword);
        verify(passwordEncoder).encode(changePasswordRequest.getNewPassword());
        verify(userRepository).save(user);
    }

    //Method: setOfflineUser

    @Test
    void setOfflineUser_sends_no_events_when_user_has_no_friends(){
        Long userId = user.getId();

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of());

        userService.setOfflineUser(userId);

        verify(userRepository).updateUserStatusOffline(userId);
        verify(userRepository, never()).updateUserStatusOnline(anyLong());
        verify(messagingTemplate, never()).convertAndSend(anyString(), any(UserStatusEventDTO.class));
    }

    @Test
    void setOfflineUser_sends_offline_status_to_receiver_when_user_is_sender(){
        Long userId = user.getId();

        User friend = new User();
        friend.setId(2L);

        FriendRequest friendship = new FriendRequest();
        friendship.setSender(user);
        friendship.setReceiver(friend);

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of(friendship));

        userService.setOfflineUser(userId);

        verify(userRepository).updateUserStatusOffline(userId);
        verify(userRepository, never()).updateUserStatusOnline(anyLong());
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + friend.getId() + ".status"), userStatusEventDTOArgumentCaptor.capture());

        UserStatusEventDTO event = userStatusEventDTOArgumentCaptor.getValue();

        assertEquals(userId, event.getUserId());
        assertEquals("offline", event.getStatus());
    }

    @Test
    void setOfflineUser_sends_offline_status_to_sender_when_user_is_receiver(){
        Long userId = user.getId();
        Long friendId = userId + 1;

        User friend = new User();
        friend.setId(friendId);

        FriendRequest friendship = new FriendRequest();
        friendship.setSender(friend);
        friendship.setReceiver(user);

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of(friendship));

        userService.setOfflineUser(userId);

        verify(userRepository).updateUserStatusOffline(userId);
        verify(userRepository, never()).updateUserStatusOnline(anyLong());
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + friendId + ".status"), userStatusEventDTOArgumentCaptor.capture());

        UserStatusEventDTO event = userStatusEventDTOArgumentCaptor.getValue();

        assertEquals(userId, event.getUserId());
        assertEquals("offline", event.getStatus());
    }

    @Test
    void setOfflineUser_sends_offline_status_to_all_friends_when_user_has_several_friendships(){
        Long userId = user.getId();
        Long firstFriendId = userId + 1;
        Long secondFriendId = userId + 2;

        User firstFriend = new User();
        firstFriend.setId(firstFriendId);

        User secondFriend = new User();
        secondFriend.setId(secondFriendId);

        FriendRequest userIsSender = new FriendRequest();
        userIsSender.setSender(user);
        userIsSender.setReceiver(firstFriend);

        FriendRequest userIsReceiver = new FriendRequest();
        userIsReceiver.setSender(secondFriend);
        userIsReceiver.setReceiver(user);

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of(userIsSender, userIsReceiver));

        userService.setOfflineUser(userId);

        verify(userRepository).updateUserStatusOffline(userId);
        verify(userRepository, never()).updateUserStatusOnline(anyLong());
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + firstFriendId + ".status"), userStatusEventDTOArgumentCaptor.capture());
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + secondFriendId + ".status"), userStatusEventDTOArgumentCaptor.capture());
        verifyNoMoreInteractions(messagingTemplate);

        List<UserStatusEventDTO> events = userStatusEventDTOArgumentCaptor.getAllValues();

        assertEquals(2, events.size());

        for(UserStatusEventDTO event : events){
            assertEquals(userId, event.getUserId());
            assertEquals("offline", event.getStatus());
        }
    }

    //Method: setOnlineUser

    @Test
    void setOnlineUser_sends_no_events_when_user_has_no_friends(){
        Long userId = user.getId();

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of());

        userService.setOnlineUser(userId);

        verify(userRepository).updateUserStatusOnline(userId);
        verify(userRepository, never()).updateUserStatusOffline(anyLong());
        verify(messagingTemplate, never()).convertAndSend(anyString(), any(UserStatusEventDTO.class));
    }

    @Test
    void setOnlineUser_sends_online_status_to_receiver_when_user_is_sender(){
        Long userId = user.getId();
        Long friendId = userId + 1;

        User friend = new User();
        friend.setId(friendId);

        FriendRequest friendship = new FriendRequest();
        friendship.setSender(user);
        friendship.setReceiver(friend);

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of(friendship));

        userService.setOnlineUser(userId);

        verify(userRepository).updateUserStatusOnline(userId);
        verify(userRepository, never()).updateUserStatusOffline(anyLong());
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + friendId + ".status"), userStatusEventDTOArgumentCaptor.capture());

        UserStatusEventDTO event = userStatusEventDTOArgumentCaptor.getValue();

        assertEquals(userId, event.getUserId());
        assertEquals("online", event.getStatus());
    }

    @Test
    void setOnlineUser_sends_online_status_to_sender_when_user_is_receiver(){
        Long userId = user.getId();
        Long friendId = userId + 1;

        User friend = new User();
        friend.setId(friendId);

        FriendRequest friendship = new FriendRequest();
        friendship.setSender(friend);
        friendship.setReceiver(user);

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of(friendship));

        userService.setOnlineUser(userId);

        verify(userRepository).updateUserStatusOnline(userId);
        verify(userRepository, never()).updateUserStatusOffline(anyLong());
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + friendId + ".status"), userStatusEventDTOArgumentCaptor.capture());

        UserStatusEventDTO event = userStatusEventDTOArgumentCaptor.getValue();

        assertEquals(userId, event.getUserId());
        assertEquals("online", event.getStatus());
    }

    @Test
    void setOnlineUser_sends_online_status_to_all_friends_when_user_has_several_friendships(){
        Long userId = user.getId();
        Long firstFriendId = userId + 1;
        Long secondFriendId = userId + 2;

        User firstFriend = new User();
        firstFriend.setId(firstFriendId);

        User secondFriend = new User();
        secondFriend.setId(secondFriendId);

        FriendRequest userIsSender = new FriendRequest();
        userIsSender.setSender(user);
        userIsSender.setReceiver(firstFriend);

        FriendRequest userIsReceiver = new FriendRequest();
        userIsReceiver.setSender(secondFriend);
        userIsReceiver.setReceiver(user);

        when(friendRequestRepository.findAcceptedFriendships(userId)).thenReturn(List.of(userIsSender, userIsReceiver));

        userService.setOnlineUser(userId);

        verify(userRepository).updateUserStatusOnline(userId);
        verify(userRepository, never()).updateUserStatusOffline(anyLong());
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + firstFriendId + ".status"), userStatusEventDTOArgumentCaptor.capture());
        verify(messagingTemplate).convertAndSend(eq("/queue/user." + secondFriendId + ".status"), userStatusEventDTOArgumentCaptor.capture());
        verifyNoMoreInteractions(messagingTemplate);

        List<UserStatusEventDTO> events = userStatusEventDTOArgumentCaptor.getAllValues();

        assertEquals(2, events.size());

        for(UserStatusEventDTO event : events){
            assertEquals(userId, event.getUserId());
            assertEquals("online", event.getStatus());
        }
    }
}