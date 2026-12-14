using UnityEngine.Playables;

namespace UnityEngine.Timeline;

internal abstract class RuntimeClipBase : IInterval
{
	public abstract double start { get; }

	public abstract double duration { get; }

	public int intervalBit { get; set; }

	public abstract bool enable { set; }

	public long intervalStart => DiscreteTime.GetNearestTick(start);

	public long intervalEnd => DiscreteTime.GetNearestTick(start + duration);

	public abstract void EvaluateAt(double localTime, FrameData frameData);
}
