using System;

namespace Tanio.Client.Game
{
    /// <summary>
    /// The 20 Hz step of the client (game-protocol.md §8.2 rule 1): fixed steps of 50 ms from real time, at most 2 per frame;
    /// time lost in a pause (the app in the background, a long frame) isn't made up.
    /// <code>
    /// int steps = clock.Advance(Time.unscaledDeltaTime);
    /// for (int i = 0; i &lt; steps; i++) { int seq = game.SendInput(...); Predict(seq, ...); }
    /// </code>
    /// </summary>
    public sealed class StepClock
    {
        readonly double step;
        readonly int maxSteps;
        double waiting;

        public StepClock() : this(1.0 / GameProtocol.TickRate, 2)
        {
        }

        public StepClock(double stepSeconds, int maxStepsPerFrame)
        {
            if (!(stepSeconds > 0)) throw new ArgumentOutOfRangeException("stepSeconds");
            if (maxStepsPerFrame < 1) throw new ArgumentOutOfRangeException("maxStepsPerFrame");
            step = stepSeconds;
            maxSteps = maxStepsPerFrame;
        }

        /// <summary>How far the time is into the next step, 0 … 1: for drawing between two steps.</summary>
        public double Alpha { get { return waiting / step; } }

        /// <summary>Adds the time of one frame and returns the steps to run now.</summary>
        public int Advance(double deltaSeconds)
        {
            if (!(deltaSeconds > 0)) return 0; // also NaN
            double most = (maxSteps + 1) * step;
            if (deltaSeconds > most) deltaSeconds = most; // a long pause, also infinity: the rest is dropped below anyway
            waiting += deltaSeconds;
            int steps = 0;
            while (waiting >= step && steps < maxSteps)
            {
                waiting -= step;
                steps++;
            }
            if (waiting >= step) waiting %= step; // the rest of a pause is dropped
            return steps;
        }

        /// <summary>Starts again without waiting time, for a new connection.</summary>
        public void Reset()
        {
            waiting = 0;
        }
    }
}
