package com.pikselblok.pikselagent.input;

import org.jspecify.annotations.Nullable;

/**
 * GLFW key codes (the numbers 1.21.11 to 26.2 use, and what most docs list) to vanilla key names. 26.3 and later use
 * SDL scancodes instead, so a numeric key is translated to its name first and the name to the running release's code.
 * Generated from the 26.2 InputConstants key table.
 */
final class GlfwKeyCodes {
    private GlfwKeyCodes() {}

    /** The name after "key.keyboard.", or null for a code vanilla has no name for. */
    static @Nullable String vanillaNameOf(int glfwKeyCode) {
        return switch (glfwKeyCode) {
            case 48 -> "0";
            case 49 -> "1";
            case 50 -> "2";
            case 51 -> "3";
            case 52 -> "4";
            case 53 -> "5";
            case 54 -> "6";
            case 55 -> "7";
            case 56 -> "8";
            case 57 -> "9";
            case 65 -> "a";
            case 66 -> "b";
            case 67 -> "c";
            case 68 -> "d";
            case 69 -> "e";
            case 70 -> "f";
            case 71 -> "g";
            case 72 -> "h";
            case 73 -> "i";
            case 74 -> "j";
            case 75 -> "k";
            case 76 -> "l";
            case 77 -> "m";
            case 78 -> "n";
            case 79 -> "o";
            case 80 -> "p";
            case 81 -> "q";
            case 82 -> "r";
            case 83 -> "s";
            case 84 -> "t";
            case 85 -> "u";
            case 86 -> "v";
            case 87 -> "w";
            case 88 -> "x";
            case 89 -> "y";
            case 90 -> "z";
            case 290 -> "f1";
            case 291 -> "f2";
            case 292 -> "f3";
            case 293 -> "f4";
            case 294 -> "f5";
            case 295 -> "f6";
            case 296 -> "f7";
            case 297 -> "f8";
            case 298 -> "f9";
            case 299 -> "f10";
            case 300 -> "f11";
            case 301 -> "f12";
            case 302 -> "f13";
            case 303 -> "f14";
            case 304 -> "f15";
            case 305 -> "f16";
            case 306 -> "f17";
            case 307 -> "f18";
            case 308 -> "f19";
            case 309 -> "f20";
            case 310 -> "f21";
            case 311 -> "f22";
            case 312 -> "f23";
            case 313 -> "f24";
            case 314 -> "f25";
            case 282 -> "num.lock";
            case 320 -> "keypad.0";
            case 321 -> "keypad.1";
            case 322 -> "keypad.2";
            case 323 -> "keypad.3";
            case 324 -> "keypad.4";
            case 325 -> "keypad.5";
            case 326 -> "keypad.6";
            case 327 -> "keypad.7";
            case 328 -> "keypad.8";
            case 329 -> "keypad.9";
            case 334 -> "keypad.add";
            case 330 -> "keypad.decimal";
            case 335 -> "keypad.enter";
            case 336 -> "keypad.equal";
            case 332 -> "keypad.multiply";
            case 331 -> "keypad.divide";
            case 333 -> "keypad.subtract";
            case 264 -> "down";
            case 263 -> "left";
            case 262 -> "right";
            case 265 -> "up";
            case 39 -> "apostrophe";
            case 92 -> "backslash";
            case 44 -> "comma";
            case 61 -> "equal";
            case 96 -> "grave.accent";
            case 91 -> "left.bracket";
            case 45 -> "minus";
            case 46 -> "period";
            case 93 -> "right.bracket";
            case 59 -> "semicolon";
            case 47 -> "slash";
            case 32 -> "space";
            case 258 -> "tab";
            case 342 -> "left.alt";
            case 341 -> "left.control";
            case 340 -> "left.shift";
            case 343 -> "left.win";
            case 346 -> "right.alt";
            case 345 -> "right.control";
            case 344 -> "right.shift";
            case 347 -> "right.win";
            case 257 -> "enter";
            case 256 -> "escape";
            case 259 -> "backspace";
            case 261 -> "delete";
            case 269 -> "end";
            case 268 -> "home";
            case 260 -> "insert";
            case 267 -> "page.down";
            case 266 -> "page.up";
            case 280 -> "caps.lock";
            case 284 -> "pause";
            case 281 -> "scroll.lock";
            case 348 -> "menu";
            case 283 -> "print.screen";
            case 161 -> "world.1";
            case 162 -> "world.2";
            default -> null;
        };
    }
}
