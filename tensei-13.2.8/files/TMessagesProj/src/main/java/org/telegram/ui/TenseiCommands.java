package org.telegram.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.TenseiAI;
import org.telegram.messenger.TenseiConfig;
import org.telegram.messenger.TenseiMarkdown;
import org.telegram.messenger.TenseiVideoDownloader;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.BulletinFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;

public class TenseiCommands {

    public static boolean handle(ChatActivity chatActivity, String rawText) {
        if (chatActivity == null || rawText == null) {
            return false;
        }
        if (!TenseiConfig.commandsEnabled) {
            return false;
        }
        String text = rawText.trim();
        int account = chatActivity.getCurrentAccount();
        long dialogId = chatActivity.getDialogId();

        if (text.equals("/ping") && TenseiConfig.pingEnabled) {
            int pingMs = ConnectionsManager.native_getCurrentPingTime(account);
            sendAsUser(account, dialogId, "Pong! " + pingMs + " ms", null);
            return true;
        }

        if (TenseiConfig.aiModeEnabled && text.equals("/allmodels")) {
            handleAllModels(chatActivity);
            return true;
        }

        if (TenseiConfig.aiModeEnabled && (text.equals("/aimodel") || text.startsWith("/aimodel ") || text.equals("/aimodels"))) {
            handleAiModelCommand(chatActivity, text);
            return true;
        }

        if ((text.equals("/aimode") || text.startsWith("/aimode ")) && TenseiConfig.aiModeEnabled) {
            handleAiMode(chatActivity, text);
            return true;
        }

        if ((text.equals("/ytdl") || text.startsWith("/ytdl ")) && TenseiConfig.ytdlEnabled) {
            String query = "";
            if (text.length() > 5) {
                query = text.substring(5).trim();
            }
            if (query.isEmpty()) {
                bulletin(chatActivity, "Usage: /ytdl <video link>");
                return true;
            }
            TenseiVideoDownloader.downloadAndSend(chatActivity, query);
            return true;
        }

        return false;
    }

    // ------------------------------------------------------------------ /aimodel

    private static void handleAiModelCommand(ChatActivity chatActivity, String text) {
        int account = chatActivity.getCurrentAccount();
        long dialogId = chatActivity.getDialogId();
        String arg = text.equals("/aimodels") ? "models" : text.substring("/aimodel".length()).trim();
        if (arg.isEmpty() || arg.equals("models") || arg.equals("list")) {
            sendAsUser(account, dialogId, buildModelListText(), null);
            return;
        }
        if (!TenseiAI.isKnownModel(arg)) {
            bulletin(chatActivity, "Unknown model \"" + arg + "\" - send /aimodel for the list");
            return;
        }
        TenseiConfig.aiModel = TenseiAI.canonicalModelId(arg);
        TenseiConfig.save();
        bulletin(chatActivity, "AI model set to " + TenseiAI.modelLabel(TenseiConfig.aiModel) + " (" + TenseiConfig.aiModel + ")");
    }

    private static String buildModelListText() {
        StringBuilder sb = new StringBuilder();
        sb.append("AI models for /aimode\n");
        sb.append("Current: ").append(TenseiAI.modelLabel(TenseiConfig.aiModel))
                .append(" (").append(TenseiConfig.aiModel).append(")\n\n");
        for (String[] m : TenseiAI.MODELS) {
            sb.append(m[0].equals(TenseiConfig.aiModel) ? "▸ " : "• ");
            sb.append(m[0]).append(" - ").append(m[1]);
            if (TenseiAI.isVisionModel(m[0])) {
                sb.append(" (can see images)");
            }
            sb.append("\n");
        }
        sb.append("\nSet one with /aimodel <id>, e.g. /aimodel deepseek");
        return sb.toString();
    }

    // ------------------------------------------------------------------ /allmodels

    // Hidden live check: deliberately not registered in any command list,
    // help text or hint - it only answers when typed exactly.
    private static void handleAllModels(ChatActivity chatActivity) {
        int account = chatActivity.getCurrentAccount();
        long dialogId = chatActivity.getDialogId();
        bulletin(chatActivity, "Checking models...");
        TenseiAI.checkModels(new TenseiAI.ModelCheckCallback() {
            @Override
            public void onResult(java.util.LinkedHashMap<String, Boolean> results) {
                StringBuilder sb = new StringBuilder();
                sb.append("AI models - live check\n");
                sb.append("Current: ").append(TenseiAI.modelLabel(TenseiConfig.aiModel))
                        .append(" (").append(TenseiConfig.aiModel).append(")\n\n");
                for (String[] m : TenseiAI.MODELS) {
                    Boolean ok = results.get(m[0]);
                    sb.append(ok != null && ok ? "🟢 " : "🔴 ");
                    sb.append(m[0]).append(" - ").append(m[1]);
                    if (m[0].equals(TenseiConfig.aiModel)) {
                        sb.append(" ← current");
                    }
                    sb.append("\n");
                }
                sb.append("\nSelect: /aimodel <id> · Auto: /aimodel auto");
                sendAsUser(account, dialogId, sb.toString(), null);
            }
        });
    }

    // ------------------------------------------------------------------ /aimode

    private static void handleAiMode(ChatActivity chatActivity, String text) {
        int account = chatActivity.getCurrentAccount();
        long dialogId = chatActivity.getDialogId();
        String query = text.length() > 7 ? text.substring(7).trim() : "";

        if (query.equals("models") || query.equals("list")) {
            sendAsUser(account, dialogId, buildModelListText(), null);
            return;
        }

        MessageObject replyMsg = null;
        MessageObject threadMsg = null;
        try {
            replyMsg = chatActivity.getReplyMessage();
            threadMsg = chatActivity.getThreadMessage();
        } catch (Throwable ignored) {
        }

        if (replyMsg != null && replyMsg.messageOwner != null) {
            handleAiReply(chatActivity, replyMsg, threadMsg, query);
            return;
        }

        if (query.isEmpty()) {
            bulletin(chatActivity, "Usage: /aimode <your question> - or reply to a message with /aimode");
            return;
        }
        bulletin(chatActivity, "Asking AI...");
        final String q = query;
        TenseiAI.ask(q, TenseiConfig.aiModel, new TenseiAI.Callback() {
            @Override
            public void onResult(String answer) {
                TenseiMarkdown.Result r = TenseiMarkdown.formatQa(q, answer);
                sendAsUser(account, dialogId, r.text, r.entities);
            }

            @Override
            public void onError() {
                bulletin(chatActivity, "AI didn't respond, try again");
            }
        });
    }

    // Reply flow: the AI receives the replied-to message (text/caption and, for a
    // photo, the image itself) together with whatever the user typed after /aimode
    // (their instruction - may be empty), and the answer is posted as a reply to
    // that same message.
    private static void handleAiReply(ChatActivity chatActivity, MessageObject replyMsg, MessageObject threadMsg, String instruction) {
        int account = chatActivity.getCurrentAccount();
        long dialogId = chatActivity.getDialogId();
        TLRPC.Message owner = replyMsg.messageOwner;

        String msgText = owner.message == null ? "" : owner.message.trim();
        boolean hasPhoto = hasImageMedia(owner);
        if (msgText.isEmpty() && !hasPhoto) {
            bulletin(chatActivity, "That message has no text or photo for the AI to work with");
            return;
        }
        bulletin(chatActivity, "Asking AI...");

        final String sender = senderName(account, replyMsg);
        final String text = msgText;
        final String instr = instruction == null ? "" : instruction;

        // Fetch the image off the UI thread FIRST (may need a short download),
        // then build the prompt that matches what will actually be sent: the
        // "image is included" line is only used when the image really is
        // attached. (v13.2.2 built the claim unconditionally, so whenever the
        // image didn't reach a vision model, the AI posted "I can't see the
        // attached image" as the reply.) On any failure stay quiet: answer
        // from the message's text/caption if it has any, otherwise post
        // nothing - no error text in the chat.
        new Thread(() -> {
            final String imageBase64 = hasPhoto ? fetchImageBase64(account, replyMsg) : null;

            TenseiAI.Callback callback = new TenseiAI.Callback() {
                @Override
                public void onResult(String answer) {
                    sendAsUser(account, dialogId, answer, null, replyMsg, threadMsg);
                    clearReplyBar(chatActivity);
                }

                @Override
                public void onError() {
                    if (hasPhoto) {
                        // Quiet: a photo ask that failed posts nothing.
                        clearReplyBar(chatActivity);
                    } else {
                        bulletin(chatActivity, "AI didn't respond, try again");
                    }
                }
            };

            if (imageBase64 != null) {
                String contextPrompt = buildReplyPrompt(sender, text, true, false, instr);
                // If every vision route fails, the text chain may still answer
                // from the caption/text - with a prompt that admits the image
                // couldn't be viewed instead of claiming it is attached.
                String textFallbackPrompt = !text.isEmpty()
                        ? buildReplyPrompt(sender, text, false, true, instr) : null;
                TenseiAI.askContext(contextPrompt, imageBase64, TenseiConfig.aiModel, textFallbackPrompt, callback);
            } else if (!text.isEmpty()) {
                // No image to send (text-only message, or its photo couldn't be
                // loaded): answer from the text/caption alone; the prompt must
                // not claim an image is attached.
                String contextPrompt = buildReplyPrompt(sender, text, false, hasPhoto, instr);
                TenseiAI.askContext(contextPrompt, null, TenseiConfig.aiModel, null, callback);
            } else {
                // Photo-only message and the image couldn't be loaded: stay
                // quiet, post nothing.
                AndroidUtilities.runOnUIThread(() -> clearReplyBar(chatActivity));
            }
        }, "tensei-ai-reply").start();
    }

    // imageAttached: the request really carries the image (say so).
    // imageMissed: the message had a photo that could not be viewed (say that
    // instead - never claim an attachment that isn't in the request).
    private static String buildReplyPrompt(String sender, String msgText, boolean imageAttached, boolean imageMissed, String instruction) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("You are replying to a message in a Telegram chat.\n");
        if (!msgText.isEmpty()) {
            prompt.append("The message");
            if (sender != null) {
                prompt.append(" from ").append(sender);
            }
            prompt.append(" says:\n\"\"\"\n").append(msgText).append("\n\"\"\"\n");
        } else if (sender != null) {
            prompt.append("The message from ").append(sender).append(" is the attached image (no caption).\n");
        }
        if (imageAttached) {
            prompt.append("The image attached to that message is included with this request - look at it.\n");
        } else if (imageMissed) {
            prompt.append("That message also had an image, but it could not be loaded for viewing - reply to the text only, and do not claim to have seen the image.\n");
        }
        if (instruction != null && !instruction.isEmpty()) {
            prompt.append("The user's instruction for the reply: ").append(instruction).append("\n");
            prompt.append("Write the reply following that instruction, using the message above as context.");
        } else {
            prompt.append("Write the reply to that message: answer it if it asks something, "
                    + "otherwise respond to it naturally and helpfully.");
        }
        return prompt.toString();
    }

    private static boolean hasImageMedia(TLRPC.Message owner) {
        try {
            if (owner.media instanceof TLRPC.TL_messageMediaPhoto && owner.media.photo != null) {
                return true;
            }
            if (owner.media instanceof TLRPC.TL_messageMediaDocument && owner.media.document != null
                    && owner.media.document.mime_type != null
                    && owner.media.document.mime_type.startsWith("image/")) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String senderName(int account, MessageObject msg) {
        try {
            long senderId = msg.getSenderId();
            if (senderId > 0) {
                TLRPC.User user = MessagesController.getInstance(account).getUser(senderId);
                if (user != null) {
                    String name = UserObject.getUserName(user);
                    if (name != null && !name.trim().isEmpty()) {
                        return name.trim();
                    }
                }
            } else if (senderId < 0) {
                TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-senderId);
                if (chat != null && chat.title != null && !chat.title.trim().isEmpty()) {
                    return chat.title.trim();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    // Returns a base64 JPEG (max ~1024px) of the message's photo, or null if the file
    // can't be obtained in time - callers then fall back to text-only context.
    private static String fetchImageBase64(int account, MessageObject msg) {
        try {
            TLRPC.Message owner = msg.messageOwner;
            File file = null;
            if (owner.media instanceof TLRPC.TL_messageMediaPhoto && owner.media.photo != null) {
                // ignoreStripped: a stripped size carries no downloadable file.
                TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(owner.media.photo.sizes, 1024, false, null, true);
                if (size == null || size.location == null) {
                    return null;
                }
                file = FileLoader.getInstance(account).getPathToAttach(size);
                if (file == null || !file.exists() || file.length() == 0) {
                    // The location MUST come from getForPhoto: getForMessage
                    // returns null for every real photo size, and loadFile
                    // silently does nothing with a null location - so the
                    // download never started and the poll below always timed
                    // out with no image (the swipe-reply photo bug).
                    FileLoader.getInstance(account).loadFile(
                            ImageLocation.getForPhoto(size, owner.media.photo), msg, null,
                            FileLoader.PRIORITY_NORMAL, 0);
                }
            } else if (owner.media instanceof TLRPC.TL_messageMediaDocument && owner.media.document != null) {
                file = FileLoader.getInstance(account).getPathToMessage(owner);
                if (file == null || !file.exists() || file.length() == 0) {
                    FileLoader.getInstance(account).loadFile(
                            owner.media.document, msg, FileLoader.PRIORITY_NORMAL, 0);
                }
            }
            if (file == null) {
                return null;
            }
            long deadline = System.currentTimeMillis() + 12000L;
            while ((!file.exists() || file.length() == 0) && System.currentTimeMillis() < deadline) {
                try {
                    Thread.sleep(300L);
                } catch (InterruptedException e) {
                    return null;
                }
            }
            if (!file.exists() || file.length() == 0) {
                return null;
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            int sample = 1;
            while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
            if (bitmap == null) {
                return null;
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, baos);
            bitmap.recycle();
            return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void clearReplyBar(ChatActivity chatActivity) {
        try {
            if (chatActivity.getChatActivityEnterView() != null) {
                chatActivity.getChatActivityEnterView().setReplyingMessageObject(null, null);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ sending

    private static void sendAsUser(int account, long dialogId, String text,
                                   ArrayList<TLRPC.MessageEntity> entities) {
        sendAsUser(account, dialogId, text, entities, null, null);
    }

    private static void sendAsUser(int account, long dialogId, String text,
                                   ArrayList<TLRPC.MessageEntity> entities,
                                   MessageObject replyTo, MessageObject replyTop) {
        try {
            SendMessagesHelper.getInstance(account).sendMessage(
                    SendMessagesHelper.SendMessageParams.of(
                            text, dialogId,
                            replyTo, replyTop, null,
                            false, entities, null, null,
                            true, 0, 0, null, false));
        } catch (Exception e) {
            try {
                org.telegram.messenger.FileLog.e(e);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void bulletin(ChatActivity chatActivity, String text) {
        boolean shown = false;
        try {
            BulletinFactory.of(chatActivity)
                    .createSimpleBulletin(R.raw.star_premium_2, text)
                    .show();
            shown = true;
        } catch (Exception ignored) {
        }
        if (!shown) {
            // Fallback so /aimode errors are never silent (e.g. activity gone).
            try {
                android.widget.Toast.makeText(
                        org.telegram.messenger.ApplicationLoader.applicationContext,
                        text, android.widget.Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {
            }
        }
    }
}
