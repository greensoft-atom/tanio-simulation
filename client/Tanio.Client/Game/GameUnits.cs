using System;

namespace Tanio.Client.Game
{
    /// <summary>
    /// The game values of game-protocol.md §3.3 in game units, as the Java class Values of the server rounds them (half up).
    /// x is right, z is up on the screen; angles turn clockwise from +z, so the direction of angle a is (sin a, cos a): the
    /// rotation about the y axis of Unity, in degrees.
    /// </summary>
    public static class GameUnits
    {
        /// <summary>pos: 64 steps per u, ±511.98 u.</summary>
        public const float PosStepsPerUnit = 64f;
        /// <summary>Drone places: 4 steps per u.</summary>
        public const float DroneStepsPerUnit = 4f;
        /// <summary>speed16: 256 steps per u/s.</summary>
        public const float SpeedStepsPerUnit = 256f;

        public static float PosToUnits(int wire)
        {
            return wire / PosStepsPerUnit;
        }

        /// <summary>A coordinate as pos, kept inside ±511.98 u.</summary>
        public static short UnitsToPos(float units)
        {
            return (short)Rounded(units * (double)PosStepsPerUnit, short.MinValue, short.MaxValue);
        }

        public static float DroneOffsetToUnits(int wire)
        {
            return wire / DroneStepsPerUnit;
        }

        public static float Speed16ToUnits(int wire)
        {
            return wire / SpeedStepsPerUnit;
        }

        /// <summary>ang16 (65,536 steps per turn) in degrees, 0 … 360.</summary>
        public static float Ang16ToDegrees(int wire)
        {
            return wire * (360f / 65536f);
        }

        /// <summary>Any angle in degrees as ang16, for Input.aim.</summary>
        public static ushort DegreesToAng16(float degrees)
        {
            return Turn16(degrees / 360.0);
        }

        public static float Ang16ToRadians(int wire)
        {
            return (float)(wire / 65536.0 * 2 * Math.PI);
        }

        public static ushort RadiansToAng16(float radians)
        {
            return Turn16(radians / (2 * Math.PI));
        }

        /// <summary>ang8 (256 steps per turn, the turret of other tanks) in degrees.</summary>
        public static float Ang8ToDegrees(int wire)
        {
            return wire * (360f / 256f);
        }

        /// <summary>frac8 as a share of 0 … 1.</summary>
        public static float Frac8ToShare(int wire)
        {
            return wire / 255f;
        }

        /// <summary>One axis of a move, −1 … 1 (a joystick), as Input.moveX or moveZ: −127 … 127.</summary>
        public static sbyte MoveAxis(float value)
        {
            return (sbyte)Rounded(value * 127.0, -127, 127);
        }

        /// <summary>a − b for numbers that wrap at 65,536 (seq, the low bits of a tick): positive if a is newer (RFC 1982).</summary>
        public static int SerialDiff16(int a, int b)
        {
            return unchecked((short)(a - b));
        }

        /// <summary>
        /// Rounded half up (as Java's Math.round) and kept in min … max; NaN is 0. Clamped as a double before the cast, because
        /// C# leaves the cast of NaN, infinity or a huge double to an integer open, and x64 and ARM give different numbers.
        /// </summary>
        static long Rounded(double value, long min, long max)
        {
            if (double.IsNaN(value)) return 0;
            double r = Math.Floor(value + 0.5);
            if (r <= min) return min;
            if (r >= max) return max;
            return (long)r;
        }

        /// <summary>A share of a turn as ang16, any angle turned into 0 … 65,535; NaN and infinity are 0.</summary>
        static ushort Turn16(double turns)
        {
            if (double.IsNaN(turns) || double.IsInfinity(turns)) return 0;
            double part = turns - Math.Floor(turns); // 0 ≤ part < 1
            return (ushort)((long)Math.Floor(part * 65536 + 0.5) & 0xFFFF);
        }
    }
}
