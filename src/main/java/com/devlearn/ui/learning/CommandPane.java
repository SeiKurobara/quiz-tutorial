package com.devlearn.ui.learning;

import javax.swing.*;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import java.awt.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CommandPane extends JTextPane {
    private static final Pattern TOKEN = Pattern.compile(
            "(?<comment>#[^\\n]*)|(?<string>\"(?:\\\\.|[^\"\\\\])*\"|'[^']*')"
            + "|(?<operator>[|&;<>]+)|(?<flag>(?<!\\S)--?[\\w-]+)|(?<word>[^\\s|&;<>\"']+)|\\n");

    public CommandPane(String command, int size) {
        setEditable(false);
        setBackground(new Color(0x101B30));
        setForeground(new Color(0xE2E8F0));
        setFont(new Font(Font.MONOSPACED, Font.PLAIN, size));
        setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        ((javax.swing.text.DefaultCaret) getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
        setText(command);
        Matcher tokens = TOKEN.matcher(command);
        boolean first = true;
        while (tokens.find()) {
            boolean separator = tokens.group("operator") != null || tokens.group().equals("\n");
            Color color = tokens.group("comment") != null ? new Color(0xA1AEC2)
                    : tokens.group("string") != null ? new Color(0x86EFAC)
                    : separator ? new Color(0xF9A8D4)
                    : tokens.group("flag") != null ? new Color(0xFCD34D)
                    : first ? new Color(0x7DD3FC) : getForeground();
            SimpleAttributeSet style = new SimpleAttributeSet();
            StyleConstants.setForeground(style, color);
            getStyledDocument().setCharacterAttributes(tokens.start(), tokens.end() - tokens.start(), style, false);
            first = separator;
        }
    }
}
